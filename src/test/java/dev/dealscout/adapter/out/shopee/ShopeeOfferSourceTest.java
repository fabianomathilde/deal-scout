package dev.dealscout.adapter.out.shopee;

import static dev.dealscout.TestData.category;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dealscout.domain.Category;
import dev.dealscout.domain.Offer;
import dev.dealscout.domain.Weights;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ShopeeOfferSourceTest {

  private final List<String> calls = new ArrayList<>();

  private static ShopeeOffer shopeeOffer(long id) {
    return new ShopeeOffer(id, "Item " + id, 99.9, 0.08, 1200, 4.8, 0.25, "https://img/" + id,
        "https://p/" + id, "https://o/" + id, "Store", true, Instant.parse("2027-01-01T00:00:00Z"));
  }

  private final ShopeeApi api = new ShopeeApi() {
    @Override
    public List<ShopeeOffer> searchByKeyword(String keyword, int sortType, int page, int limit) {
      calls.add("keyword " + keyword + " p" + page);
      if (keyword.equals("broken")) {
        throw new ShopeeApiException(ShopeeApiException.RATE_LIMITED, "slow down");
      }
      return List.of(shopeeOffer(1), shopeeOffer(2));
    }

    @Override
    public List<ShopeeOffer> searchByCategory(long categoryId, int sortType, int page, int limit) {
      calls.add("category " + categoryId + " p" + page);
      return List.of(shopeeOffer(2), shopeeOffer(3));
    }

    @Override
    public String shortLink(String originUrl, List<String> subIds) {
      throw new ShopeeApiException(10020, "bad signature");
    }
  };

  @Test
  void mapsOffersAndMergesDuplicates() {
    Category category = new Category("home", "Home", List.of("air fryer", "broken"),
        Map.of("shopee", List.of(100L), "other", List.of(999L)), 300, 4.5, 1, 3,
        new Weights(0.25, 0.30, 0.25, 0.10, 0.10), List.of());

    List<Offer> offers = new ShopeeOfferSource(api, 2).fetch(category);

    assertEquals(List.of("shopee_1", "shopee_2", "shopee_3"), offers.stream().map(Offer::productId).toList());
    assertEquals(List.of("keyword air fryer p1", "keyword broken p1", "category 100 p1",
        "keyword air fryer p2", "keyword broken p2", "category 100 p2"), calls);
    Offer first = offers.get(0);
    assertEquals("https://o/1", first.productUrl());
    assertEquals(1200, first.totalSales());
    assertTrue(first.officialShop());
  }

  @Test
  void returnsNoLinkWhenShopeeFails() {
    assertEquals(Optional.empty(),
        new ShopeeOfferSource(api, 1).affiliateLink("https://o/1", List.of("review", "home")));
  }

  @Test
  void usesOnlyItsOwnCategoryIds() {
    new ShopeeOfferSource(api, 1).fetch(category());
    assertEquals(List.of("keyword air fryer p1"), calls);
  }
}
