package dev.dealscout.application;

import static dev.dealscout.TestData.NOW;
import static dev.dealscout.TestData.category;
import static dev.dealscout.TestData.offer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dealscout.adapter.out.memory.InMemoryProductRepository;
import dev.dealscout.application.port.out.AffiliateLinks;
import dev.dealscout.application.port.out.OfferSource;
import dev.dealscout.application.port.out.ReviewNotifier;
import dev.dealscout.domain.Category;
import dev.dealscout.domain.Offer;
import dev.dealscout.domain.Product;
import dev.dealscout.domain.scoring.ScoredOffer;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CollectOffersServiceTest {

  private final InMemoryProductRepository repository = new InMemoryProductRepository();
  private final List<List<ScoredOffer>> sent = new ArrayList<>();
  private final List<List<String>> linkTags = new ArrayList<>();

  private final ReviewNotifier notifier = (Category category, List<ScoredOffer> offers) -> sent.add(offers);

  private final AffiliateLinks links = new AffiliateLinks() {
    @Override
    public String source() {
      return "shopee";
    }

    @Override
    public Optional<String> affiliateLink(String productUrl, List<String> trackingTags) {
      linkTags.add(trackingTags);
      return Optional.of("https://s.example/" + productUrl.hashCode());
    }
  };

  private static OfferSource source(List<Offer> offers) {
    return new OfferSource() {
      @Override
      public String source() {
        return "shopee";
      }

      @Override
      public List<Offer> fetch(Category category) {
        return offers;
      }
    };
  }

  private CollectOffersService service(OfferSource source, ReviewNotifier notifier) {
    return new CollectOffersService(List.of(source), List.of(links), repository, notifier,
        Clock.fixed(NOW, ZoneOffset.UTC), "review");
  }

  private Product stored(String id) {
    return repository.findAll(List.of(id)).get(id);
  }

  @Test
  void storesEveryOfferAndSendsTheTopOnes() {
    List<Offer> offers = List.of(
        offer(1, 100, 5000, 4.9, 0.3),
        offer(2, 100, 4000, 4.8, 0.2),
        offer(3, 100, 3000, 4.7, 0.1),
        offer(4, 100, 2000, 4.6, 0.05),
        offer(5, 100, 100, 4.9, 0.5));

    Map<String, List<ScoredOffer>> result = service(source(offers), notifier).collect(List.of(category()));

    assertEquals(5, repository.size());
    assertEquals(3, result.get("home").size());
    assertEquals(1, sent.size());
    assertEquals(List.of("review", "home"), linkTags.get(0));
    for (ScoredOffer offer : result.get("home")) {
      Product saved = stored(offer.product().id());
      assertNotNull(saved.affiliateUrl());
      assertEquals(NOW, saved.lastNotifiedAt());
    }
    Product filtered = stored("shopee_5");
    assertNull(filtered.lastNotifiedAt());
    assertEquals(1, filtered.snapshots().size());
  }

  @Test
  void doesNotResendWithinAWeek() {
    List<Offer> offers = List.of(offer(1, 100, 5000, 4.9, 0.3));
    service(source(offers), notifier).collect(List.of(category()));

    Map<String, List<ScoredOffer>> second = service(source(offers), notifier).collect(List.of(category()));

    assertTrue(second.get("home").isEmpty());
    assertEquals(2, stored("shopee_1").snapshots().size());
  }

  @Test
  void keepsSnapshotsWhenTheNotificationFails() {
    ReviewNotifier failing = (category, offers) -> {
      throw new IllegalStateException("down");
    };

    assertTrue(service(source(List.of(offer(1, 100, 5000, 4.9, 0.3))), failing)
        .collect(List.of(category())).get("home").isEmpty());
    assertNull(stored("shopee_1").lastNotifiedAt());
    assertEquals(1, stored("shopee_1").snapshots().size());
  }

  @Test
  void carriesOnWhenASourceFails() {
    OfferSource broken = new OfferSource() {
      @Override
      public String source() {
        return "broken";
      }

      @Override
      public List<Offer> fetch(Category category) {
        throw new IllegalStateException("down");
      }
    };
    CollectOffersService service = new CollectOffersService(
        List.of(broken, source(List.of(offer(1, 100, 5000, 4.9, 0.3)))), List.of(links), repository,
        notifier, Clock.fixed(NOW, ZoneOffset.UTC), "review");

    assertEquals(1, service.collect(List.of(category())).get("home").size());
  }
}
