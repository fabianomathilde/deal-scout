package dev.dealscout.adapter.out.shopee;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Minimal client for the Shopee Affiliate Open API (GraphQL). */
public class ShopeeClient implements ShopeeApi {

  /** productOfferV2 sortType values. */
  public static final int SORT_BY_SALES = 2;
  public static final int SORT_BY_COMMISSION = 5;

  private static final String OFFER_FIELDS =
      "itemId productName priceMin priceMax commissionRate sales ratingStar priceDiscountRate"
          + " imageUrl productLink offerLink shopName shopType periodEndTime";

  private static final int MAX_ATTEMPTS = 3;

  private final HttpClient http;
  private final URI endpoint;
  private final ShopeeSigner signer;
  private final Clock clock;
  private final ObjectMapper mapper = new ObjectMapper();
  private final Duration backoff;

  public ShopeeClient(String endpoint, String appId, String secret) {
    this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
        endpoint, new ShopeeSigner(appId, secret), Clock.systemUTC(), Duration.ofSeconds(5));
  }

  ShopeeClient(HttpClient http, String endpoint, ShopeeSigner signer, Clock clock, Duration backoff) {
    this.http = http;
    this.endpoint = URI.create(endpoint);
    this.signer = signer;
    this.clock = clock;
    this.backoff = backoff;
  }

  /** Searches offers by keyword. */
  @Override
  public List<ShopeeOffer> searchByKeyword(String keyword, int sortType, int page, int limit) {
    String args = "keyword: " + quote(keyword) + ", sortType: " + sortType + ", page: " + page + ", limit: " + limit;
    return productOffers(args);
  }

  /** Lists offers of one Shopee category. */
  @Override
  public List<ShopeeOffer> searchByCategory(long categoryId, int sortType, int page, int limit) {
    String args = "productCatId: " + categoryId + ", sortType: " + sortType + ", page: " + page + ", limit: " + limit;
    return productOffers(args);
  }

  /** Turns a Shopee link into a short affiliate link carrying up to five tracking tags. */
  @Override
  public String shortLink(String originUrl, List<String> subIds) {
    StringBuilder ids = new StringBuilder();
    for (String subId : subIds.subList(0, Math.min(5, subIds.size()))) {
      if (!ids.isEmpty()) {
        ids.append(", ");
      }
      ids.append(quote(subId));
    }
    String query = "mutation { generateShortLink(input: { originUrl: " + quote(originUrl)
        + ", subIds: [" + ids + "] }) { shortLink } }";
    JsonNode data = execute(query);
    return data.path("generateShortLink").path("shortLink").asText(null);
  }

  private List<ShopeeOffer> productOffers(String args) {
    String query = "{ productOfferV2(" + args + ") { nodes { " + OFFER_FIELDS + " } pageInfo { page limit hasNextPage } } }";
    JsonNode nodes = execute(query).path("productOfferV2").path("nodes");
    List<ShopeeOffer> offers = new ArrayList<>();
    for (JsonNode node : nodes) {
      offers.add(toOffer(node));
    }
    return offers;
  }

  private JsonNode execute(String query) {
    ObjectNode body = mapper.createObjectNode().put("query", query);
    String payload = body.toString();
    for (int attempt = 1; ; attempt++) {
      try {
        return send(payload);
      } catch (ShopeeApiException e) {
        if (!e.rateLimited() || attempt >= MAX_ATTEMPTS) {
          throw e;
        }
        sleep(backoff.multipliedBy(attempt));
      }
    }
  }

  private JsonNode send(String payload) {
    long timestamp = clock.instant().getEpochSecond();
    HttpRequest request = HttpRequest.newBuilder(endpoint)
        .timeout(Duration.ofSeconds(30))
        .header("Content-Type", "application/json")
        .header("Authorization", signer.authorization(timestamp, payload))
        .POST(HttpRequest.BodyPublishers.ofString(payload))
        .build();
    try {
      HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
      JsonNode root = mapper.readTree(response.body());
      JsonNode errors = root.path("errors");
      if (errors.isArray() && !errors.isEmpty()) {
        JsonNode first = errors.get(0);
        int code = first.path("extensions").path("code").asInt(-1);
        throw new ShopeeApiException(code, first.path("message").asText("unknown error"));
      }
      if (response.statusCode() >= 400) {
        throw new ShopeeApiException(response.statusCode(), "HTTP status " + response.statusCode());
      }
      return root.path("data");
    } catch (IOException e) {
      throw new ShopeeApiException(-1, "request failed: " + e.getMessage());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new ShopeeApiException(-1, "interrupted");
    }
  }

  static ShopeeOffer toOffer(JsonNode node) {
    double price = number(node, "priceMin");
    if (price <= 0) {
      price = number(node, "priceMax");
    }
    long periodEnd = (long) number(node, "periodEndTime");
    return new ShopeeOffer(
        (long) number(node, "itemId"),
        node.path("productName").asText(""),
        price,
        number(node, "commissionRate"),
        (long) number(node, "sales"),
        number(node, "ratingStar"),
        discountFraction(number(node, "priceDiscountRate")),
        node.path("imageUrl").asText(null),
        node.path("productLink").asText(null),
        node.path("offerLink").asText(null),
        node.path("shopName").asText(null),
        isOfficial(node.path("shopType")),
        periodEnd > 0 ? Instant.ofEpochSecond(periodEnd) : null);
  }

  /** Shopee sends some numbers as strings ("12.90"). */
  private static double number(JsonNode node, String field) {
    JsonNode value = node.path(field);
    if (value.isNumber()) {
      return value.asDouble();
    }
    if (value.isTextual()) {
      try {
        return Double.parseDouble(value.asText().trim());
      } catch (NumberFormatException e) {
        return 0;
      }
    }
    return 0;
  }

  /** The discount may come as 25 (percent) or 0.25 (fraction); always return a fraction. */
  private static double discountFraction(double raw) {
    return raw > 1 ? raw / 100.0 : raw;
  }

  /** shopType lists the shop's badges; 1 is Shopee Mall (official shop). */
  private static boolean isOfficial(JsonNode shopType) {
    if (shopType.isArray()) {
      for (JsonNode type : shopType) {
        if (type.asInt() == 1) {
          return true;
        }
      }
      return false;
    }
    return shopType.asInt() == 1;
  }

  static String quote(String value) {
    StringBuilder out = new StringBuilder("\"");
    for (char c : value.toCharArray()) {
      switch (c) {
        case '"' -> out.append("\\\"");
        case '\\' -> out.append("\\\\");
        case '\n' -> out.append("\\n");
        case '\r' -> out.append("\\r");
        case '\t' -> out.append("\\t");
        default -> out.append(c);
      }
    }
    return out.append('"').toString();
  }

  private static void sleep(Duration duration) {
    try {
      Thread.sleep(duration.toMillis());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new ShopeeApiException(-1, "interrupted");
    }
  }
}
