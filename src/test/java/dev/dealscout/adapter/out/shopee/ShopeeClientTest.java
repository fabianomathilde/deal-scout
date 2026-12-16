package dev.dealscout.adapter.out.shopee;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ShopeeClientTest {

  private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");

  private HttpServer server;
  private final Deque<String> responses = new ArrayDeque<>();
  private final List<String> bodies = new ArrayList<>();
  private final List<String> authorizations = new ArrayList<>();
  private ShopeeClient client;

  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/graphql", exchange -> {
      bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      authorizations.add(exchange.getRequestHeaders().getFirst("Authorization"));
      byte[] out = responses.removeFirst().getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(200, out.length);
      exchange.getResponseBody().write(out);
      exchange.close();
    });
    server.start();
    String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/graphql";
    client = new ShopeeClient(HttpClient.newHttpClient(), endpoint, new ShopeeSigner("app", "key"),
        Clock.fixed(NOW, ZoneOffset.UTC), Duration.ZERO);
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  @Test
  void parsesOffersAndSignsTheExactBody() throws Exception {
    responses.add("""
        {"data":{"productOfferV2":{"nodes":[
          {"itemId":"22334455","productName":"Air fryer 4L","priceMax":"199.90","priceMin":"189.90",
           "commissionRate":"0.08","sales":1520,"ratingStar":"4.9","priceDiscountRate":25,
           "imageUrl":"https://img/1","productLink":"https://p/1","offerLink":"https://o/1",
           "shopName":"Store","shopType":[1,4],"periodEndTime":1767225600},
          {"itemId":99,"productName":"Mug","priceMax":"20","commissionRate":0.1,"sales":"10",
           "ratingStar":4.5,"priceDiscountRate":0,"shopType":2}
        ]}}}""");

    List<ShopeeOffer> offers = client.searchByKeyword("air \"fryer\"", ShopeeClient.SORT_BY_SALES, 1, 50);

    assertEquals(2, offers.size());
    ShopeeOffer first = offers.get(0);
    assertEquals(22334455L, first.itemId());
    assertEquals(189.90, first.price(), 1e-9);
    assertEquals(0.08, first.commissionRate(), 1e-9);
    assertEquals(0.25, first.priceDiscountRate(), 1e-9);
    assertTrue(first.officialShop());
    assertEquals(Instant.ofEpochSecond(1767225600), first.periodEndTime());
    ShopeeOffer second = offers.get(1);
    assertEquals(20.0, second.price(), 1e-9);
    assertEquals(10, second.sales());
    assertFalse(second.officialShop());
    assertNull(second.periodEndTime());

    String body = bodies.get(0);
    String query = new ObjectMapper().readTree(body).path("query").asText();
    assertTrue(query.contains("keyword: \"air \\\"fryer\\\"\""), query);
    assertTrue(query.contains("sortType: 2"));
    // Only fields documented for productOfferV2; an unknown field fails the whole query.
    java.util.Set<String> documented = java.util.Set.of("itemId", "productName", "priceMin", "priceMax",
        "commissionRate", "sales", "ratingStar", "priceDiscountRate", "imageUrl", "productLink", "offerLink",
        "shopName", "shopType", "periodEndTime");
    String fields = query.substring(query.indexOf("nodes {") + 7, query.indexOf("}", query.indexOf("nodes {")));
    for (String field : fields.trim().split("\\s+")) {
      assertTrue(documented.contains(field), "undocumented field " + field);
    }
    assertEquals(new ShopeeSigner("app", "key").authorization(NOW.getEpochSecond(), body),
        authorizations.get(0));
  }

  @Test
  void retriesWhenRateLimited() {
    responses.add("{\"errors\":[{\"message\":\"too many\",\"extensions\":{\"code\":10030}}]}");
    responses.add("{\"data\":{\"productOfferV2\":{\"nodes\":[]}}}");

    assertTrue(client.searchByCategory(100, ShopeeClient.SORT_BY_SALES, 1, 50).isEmpty());
    assertEquals(2, bodies.size());
  }

  @Test
  void stopsRetryingAfterThreeAttempts() {
    for (int i = 0; i < 3; i++) {
      responses.add("{\"errors\":[{\"message\":\"too many\",\"extensions\":{\"code\":10030}}]}");
    }
    ShopeeApiException e = assertThrows(ShopeeApiException.class,
        () -> client.searchByKeyword("x", 2, 1, 10));
    assertTrue(e.rateLimited());
    assertEquals(3, bodies.size());
  }

  @Test
  void doesNotRetryOtherErrors() {
    responses.add("{\"errors\":[{\"message\":\"bad sign\",\"extensions\":{\"code\":10020}}]}");
    ShopeeApiException e = assertThrows(ShopeeApiException.class,
        () -> client.searchByKeyword("x", 2, 1, 10));
    assertEquals(10020, e.code());
    assertEquals(1, bodies.size());
  }

  @Test
  void createsShortLinkWithSubIds() throws Exception {
    responses.add("{\"data\":{\"generateShortLink\":{\"shortLink\":\"https://s.shopee/abc\"}}}");

    assertEquals("https://s.shopee/abc",
        client.shortLink("https://o/1", List.of("review", "home", "a", "b", "c", "dropped")));

    String query = new ObjectMapper().readTree(bodies.get(0)).path("query").asText();
    assertTrue(query.startsWith("mutation"));
    assertTrue(query.contains("subIds: [\"review\", \"home\", \"a\", \"b\", \"c\"]"), query);
  }
}
