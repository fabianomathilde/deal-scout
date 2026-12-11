package dev.dealscout.domain.scoring;

import static dev.dealscout.TestData.NOW;
import static dev.dealscout.TestData.category;
import static dev.dealscout.TestData.snapshot;
import static dev.dealscout.TestData.withHistory;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dealscout.domain.Product;
import dev.dealscout.domain.Snapshot;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ScorerTest {

  private final Scorer scorer = new Scorer(Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void keepsARealDiscountAndMeasuresIt() {
    Product product = withHistory("1", 10, 100, 80, 2000);

    List<ScoredOffer> ranked = scorer.rank(category(), List.of(product));

    assertEquals(1, ranked.size());
    assertEquals(0.20, ranked.get(0).realDiscount(), 1e-9);
    assertEquals(20, ranked.get(0).salesPerDay(), 1e-9);
    assertEquals(6.4, ranked.get(0).earningPerSale(), 1e-9);
  }

  @Test
  void rejectsWhenThePriceIsNotBelowTheMedian() {
    Product product = withHistory("1", 10, 100, 100, 2000);
    assertEquals(Optional.of(Rejection.NO_REAL_DISCOUNT), scorer.filter(category(), product, NOW));
  }

  @Test
  void rejectsADiscountThatIsOnlyReported() {
    Product product = withHistory("1", 10, 100, 99, 2000);
    product.record(new Snapshot(NOW.plusSeconds(60), 99, 2000, 4.8, 0.08, 0.40));
    assertEquals(Optional.of(Rejection.FAKE_DISCOUNT), scorer.filter(category(), product, NOW));
  }

  @Test
  void rejectsAPriceRaisedRightBeforeTheDiscount() {
    Product product = new Product("shopee", "1");
    for (int d = 20; d >= 4; d--) {
      product.record(snapshot(NOW.minus(Duration.ofDays(d)), 100, 2000));
    }
    for (int d = 3; d >= 1; d--) {
      product.record(snapshot(NOW.minus(Duration.ofDays(d)), 150, 2000));
    }
    product.record(snapshot(NOW, 95, 2000));
    assertEquals(Optional.of(Rejection.INFLATED_BEFORE_DISCOUNT), scorer.filter(category(), product, NOW));
  }

  @Test
  void appliesTheBasicFilters() {
    Product lowRating = new Product("shopee", "a");
    lowRating.record(new Snapshot(NOW, 100, 5000, 4.2, 0.08, 0.2));
    Product fewSales = new Product("shopee", "b");
    fewSales.record(new Snapshot(NOW, 100, 50, 4.9, 0.08, 0.2));
    Product lowEarning = new Product("shopee", "c");
    lowEarning.record(new Snapshot(NOW, 9, 5000, 4.9, 0.08, 0.2));
    Product recentlySent = new Product("shopee", "d");
    recentlySent.record(new Snapshot(NOW, 100, 5000, 4.9, 0.08, 0.2));
    recentlySent.lastNotifiedAt(NOW.minus(Duration.ofDays(2)));

    assertTrue(scorer.rank(category(), List.of(lowRating, fewSales, lowEarning, recentlySent)).isEmpty());
    assertEquals(1, scorer.lastRejections().get(Rejection.LOW_RATING));
    assertEquals(1, scorer.lastRejections().get(Rejection.FEW_SALES));
    assertEquals(1, scorer.lastRejections().get(Rejection.LOW_EARNING));
    assertEquals(1, scorer.lastRejections().get(Rejection.RECENTLY_SENT));
  }

  @Test
  void usesTheReportedDiscountAtHalfWeightWhileHistoryIsShort() {
    Product fresh = new Product("shopee", "new");
    fresh.record(new Snapshot(NOW, 100, 5000, 4.5, 0.08, 0.40));

    ScoredOffer scored = scorer.rank(category(), List.of(fresh)).get(0);

    assertNull(scored.realDiscount());
    // discount 0.125 x 1, velocity 0.30 x 1, earning 0.25 x 1, trust 0, novelty 0.10 x 0.5
    assertEquals(72.5, scored.score(), 1e-9);
  }

  @Test
  void ranksTheBiggerRealDiscountFirst() {
    Product small = withHistory("small", 10, 100, 95, 2000);  // 5% off
    Product big = withHistory("big", 10, 140, 95, 2000);  // 32% off, same price

    List<ScoredOffer> ranked = scorer.rank(category(), List.of(small, big));

    assertEquals("shopee_big", ranked.get(0).product().id());
  }

  @Test
  void computesPercentilesWithTies() {
    double[] sorted = {1, 2, 2, 5};
    assertEquals(0.0, Scorer.percentile(sorted, 1), 1e-9);
    assertEquals(1.0 / 3, Scorer.percentile(sorted, 2), 1e-9);
    assertEquals(1.0, Scorer.percentile(sorted, 5), 1e-9);
  }
}
