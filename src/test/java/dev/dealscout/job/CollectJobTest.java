package dev.dealscout.job;

import static dev.dealscout.TestData.NOW;
import static dev.dealscout.TestData.category;
import static dev.dealscout.TestData.offer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dealscout.config.CategoryConfig;
import dev.dealscout.domain.Product;
import dev.dealscout.notify.Notifier;
import dev.dealscout.scoring.ScoredOffer;
import dev.dealscout.shopee.ShopeeApi;
import dev.dealscout.shopee.ShopeeApiException;
import dev.dealscout.shopee.ShopeeOffer;
import dev.dealscout.store.InMemoryProductStore;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CollectJobTest {

  private final InMemoryProductStore store = new InMemoryProductStore();
  private final List<List<ScoredOffer>> sent = new ArrayList<>();
  private final List<List<String>> shortLinkTags = new ArrayList<>();

  private final Notifier notifier = (CategoryConfig category, List<ScoredOffer> offers) -> sent.add(offers);

  private ShopeeApi shopee(List<ShopeeOffer> offers) {
    return new ShopeeApi() {
      @Override
      public List<ShopeeOffer> searchByKeyword(String keyword, int sortType, int page, int limit) {
        return offers;
      }

      @Override
      public List<ShopeeOffer> searchByCategory(long categoryId, int sortType, int page, int limit) {
        return offers;
      }

      @Override
      public String shortLink(String originUrl, List<String> subIds) {
        shortLinkTags.add(subIds);
        return "https://s.example/" + originUrl.hashCode();
      }
    };
  }

  private CollectJob job(ShopeeApi api) {
    return new CollectJob(api, store, notifier, Clock.fixed(NOW, ZoneOffset.UTC), "review", 1);
  }

  @Test
  void storesEveryOfferAndSendsTheTopOnes() {
    List<ShopeeOffer> offers = List.of(
        offer(1, 100, 5000, 4.9, 0.3),
        offer(2, 100, 4000, 4.8, 0.2),
        offer(3, 100, 3000, 4.7, 0.1),
        offer(4, 100, 2000, 4.6, 0.05),
        offer(5, 100, 100, 4.9, 0.5));

    Map<String, List<ScoredOffer>> result = job(shopee(offers)).run(List.of(category()));

    assertEquals(5, store.size());
    assertEquals(3, result.get("home").size());
    assertEquals(1, sent.size());
    assertEquals(List.of("review", "home"), shortLinkTags.get(0));
    for (ScoredOffer offer : result.get("home")) {
      Product saved = store.findAll(List.of(offer.product().id())).get(offer.product().id());
      assertNotNull(saved.affiliateUrl());
      assertEquals(NOW, saved.lastNotifiedAt());
    }
    Product filtered = store.findAll(List.of("shopee_5")).get("shopee_5");
    assertNull(filtered.lastNotifiedAt());
    assertEquals(1, filtered.snapshots().size());
  }

  @Test
  void doesNotResendWithinAWeek() {
    List<ShopeeOffer> offers = List.of(offer(1, 100, 5000, 4.9, 0.3));
    job(shopee(offers)).run(List.of(category()));
    sent.clear();

    Map<String, List<ScoredOffer>> second = job(shopee(offers)).run(List.of(category()));

    assertTrue(second.get("home").isEmpty());
    assertEquals(2, store.findAll(List.of("shopee_1")).get("shopee_1").snapshots().size());
  }

  @Test
  void keepsSnapshotsWhenTheNotificationFails() {
    Notifier failing = (category, offers) -> {
      throw new IllegalStateException("down");
    };
    CollectJob job = new CollectJob(shopee(List.of(offer(1, 100, 5000, 4.9, 0.3))), store, failing,
        Clock.fixed(NOW, ZoneOffset.UTC), "review", 1);

    assertTrue(job.run(List.of(category())).get("home").isEmpty());
    Product saved = store.findAll(List.of("shopee_1")).get("shopee_1");
    assertNull(saved.lastNotifiedAt());
    assertEquals(1, saved.snapshots().size());
  }

  @Test
  void carriesOnWhenAQueryFails() {
    ShopeeApi broken = new ShopeeApi() {
      @Override
      public List<ShopeeOffer> searchByKeyword(String keyword, int sortType, int page, int limit) {
        throw new ShopeeApiException(10030, "rate limited");
      }

      @Override
      public List<ShopeeOffer> searchByCategory(long categoryId, int sortType, int page, int limit) {
        return List.of();
      }

      @Override
      public String shortLink(String originUrl, List<String> subIds) {
        return null;
      }
    };
    assertTrue(job(broken).run(List.of(category())).get("home").isEmpty());
    assertEquals(0, store.size());
  }
}
