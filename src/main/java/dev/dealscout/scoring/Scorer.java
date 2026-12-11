package dev.dealscout.scoring;

import dev.dealscout.config.CategoryConfig;
import dev.dealscout.config.Weights;
import dev.dealscout.domain.Product;
import dev.dealscout.domain.Snapshot;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Filters and ranks the products of one category.
 *
 * <p>score = 100 x (wD*D + wV*V + wG*G + wC*C + wN*N), each signal between 0 and 1:
 *
 * <ul>
 *   <li>D, real discount: 1 - price / 30-day median price; 0% is 0, 40% or more is 1. While the
 *       history is shorter than {@link #MIN_HISTORY}, the discount reported by the marketplace is
 *       used at half weight.
 *   <li>V, sales per day: growth of total sales between runs, as a percentile in the category.
 *   <li>G, earning per sale: price x commission rate, as a percentile in the category.
 *   <li>C, trust: (rating - 4.5) / 0.5, plus 0.2 for an official shop, capped at 1.
 *   <li>N, novelty: half for never sent before, half for an offer with an end time.
 * </ul>
 */
public class Scorer {

  public static final Duration MIN_HISTORY = Duration.ofDays(7);
  public static final Duration RESEND_AFTER = Duration.ofDays(7);
  public static final Duration INFLATION_WINDOW = Duration.ofDays(15);
  static final double FULL_DISCOUNT = 0.40;
  static final double INFLATION_TOLERANCE = 1.15;
  static final double FAKE_REPORTED_MIN = 0.20;
  static final double FAKE_REAL_MAX = 0.05;

  private final Clock clock;
  private final Map<Rejection, Integer> rejections = new EnumMap<>(Rejection.class);

  public Scorer(Clock clock) {
    this.clock = clock;
  }

  /** Returns the products that pass every filter, best first. */
  public List<ScoredOffer> rank(CategoryConfig category, List<Product> products) {
    rejections.clear();
    Instant now = clock.instant();
    List<Candidate> candidates = new ArrayList<>();
    for (Product product : products) {
      Optional<Rejection> rejection = filter(category, product, now);
      if (rejection.isPresent()) {
        rejections.merge(rejection.get(), 1, Integer::sum);
      } else {
        candidates.add(candidate(product, now));
      }
    }

    double[] velocities = candidates.stream().mapToDouble(Candidate::salesPerDay).sorted().toArray();
    double[] earnings = candidates.stream().mapToDouble(Candidate::earning).sorted().toArray();
    Weights w = category.weights();

    List<ScoredOffer> ranked = new ArrayList<>();
    for (Candidate c : candidates) {
      double discountSignal;
      double discountWeight;
      if (c.realDiscount() != null) {
        discountSignal = clamp(c.realDiscount() / FULL_DISCOUNT);
        discountWeight = w.discount();
      } else {
        discountSignal = clamp(c.reportedDiscount() / FULL_DISCOUNT);
        discountWeight = w.discount() / 2;
      }
      double score = 100 * (discountWeight * discountSignal
          + w.velocity() * percentile(velocities, c.salesPerDay())
          + w.earning() * percentile(earnings, c.earning())
          + w.trust() * trust(c.latest(), c.product().officialShop())
          + w.novelty() * novelty(c.product()));
      ranked.add(new ScoredOffer(c.product(), round(score), c.latest().price(), c.realDiscount(),
          c.reportedDiscount(), c.salesPerDay(), c.earning()));
    }
    ranked.sort(Comparator.comparingDouble(ScoredOffer::score).reversed());
    return ranked;
  }

  /** Counts of rejected products by reason in the last {@link #rank} call. */
  public Map<Rejection, Integer> lastRejections() {
    return Map.copyOf(rejections);
  }

  Optional<Rejection> filter(CategoryConfig category, Product product, Instant now) {
    Snapshot latest = product.latest();
    if (latest == null || latest.price() <= 0) {
      return Optional.of(Rejection.NO_DATA);
    }
    if (latest.rating() < category.minRating()) {
      return Optional.of(Rejection.LOW_RATING);
    }
    if (latest.totalSales() < category.minTotalSales()) {
      return Optional.of(Rejection.FEW_SALES);
    }
    if (latest.price() * latest.commissionRate() < category.minEarning()) {
      return Optional.of(Rejection.LOW_EARNING);
    }
    if (product.lastNotifiedAt() != null && product.lastNotifiedAt().isAfter(now.minus(RESEND_AFTER))) {
      return Optional.of(Rejection.RECENTLY_SENT);
    }
    if (hasEnoughHistory(product)) {
      double median = medianPriceBefore(product, latest);
      double realDiscount = 1 - latest.price() / median;
      if (latest.reportedDiscountRate() >= FAKE_REPORTED_MIN && realDiscount < FAKE_REAL_MAX) {
        return Optional.of(Rejection.FAKE_DISCOUNT);
      }
      if (realDiscount <= 0) {
        return Optional.of(Rejection.NO_REAL_DISCOUNT);
      }
      if (maxPriceInWindow(product, latest, now) > median * INFLATION_TOLERANCE) {
        return Optional.of(Rejection.INFLATED_BEFORE_DISCOUNT);
      }
    }
    return Optional.empty();
  }

  private Candidate candidate(Product product, Instant now) {
    Snapshot latest = product.latest();
    Double realDiscount = hasEnoughHistory(product)
        ? 1 - latest.price() / medianPriceBefore(product, latest)
        : null;
    return new Candidate(product, latest, realDiscount, latest.reportedDiscountRate(),
        salesPerDay(product), latest.price() * latest.commissionRate());
  }

  static boolean hasEnoughHistory(Product product) {
    List<Snapshot> s = product.snapshots();
    return s.size() >= 3
        && Duration.between(s.get(0).at(), s.get(s.size() - 1).at()).compareTo(MIN_HISTORY) >= 0;
  }

  /** Median of the prices seen before the latest snapshot. */
  static double medianPriceBefore(Product product, Snapshot latest) {
    double[] prices = product.snapshots().stream()
        .filter(s -> s.at().isBefore(latest.at()))
        .mapToDouble(Snapshot::price)
        .sorted()
        .toArray();
    int n = prices.length;
    return n % 2 == 1 ? prices[n / 2] : (prices[n / 2 - 1] + prices[n / 2]) / 2;
  }

  private static double maxPriceInWindow(Product product, Snapshot latest, Instant now) {
    Instant from = now.minus(INFLATION_WINDOW);
    return product.snapshots().stream()
        .filter(s -> s.at().isAfter(from) && s.at().isBefore(latest.at()))
        .mapToDouble(Snapshot::price)
        .max()
        .orElse(latest.price());
  }

  /**
   * Sales per day over the last three days of history. With a single snapshot there is no
   * growth to measure yet, so total sales stand in and only the order within the category matters.
   */
  static double salesPerDay(Product product) {
    List<Snapshot> s = product.snapshots();
    Snapshot latest = s.get(s.size() - 1);
    Instant from = latest.at().minus(Duration.ofDays(3));
    Snapshot base = s.stream().filter(x -> !x.at().isBefore(from)).findFirst().orElse(latest);
    double days = Duration.between(base.at(), latest.at()).toMinutes() / 1440.0;
    if (base == latest || days < 0.04) {
      return latest.totalSales() / 365.0;
    }
    return Math.max(0, latest.totalSales() - base.totalSales()) / days;
  }

  static double trust(Snapshot latest, boolean officialShop) {
    return clamp((latest.rating() - 4.5) / 0.5 + (officialShop ? 0.2 : 0));
  }

  static double novelty(Product product) {
    double value = 0;
    if (product.lastNotifiedAt() == null) {
      value += 0.5;
    }
    if (product.offerEndsAt() != null) {
      value += 0.5;
    }
    return value;
  }

  /** Share of values strictly below the given one, from 0 to 1. */
  static double percentile(double[] sorted, double value) {
    if (sorted.length <= 1) {
      return 1;
    }
    int below = Arrays.binarySearch(sorted, value);
    if (below < 0) {
      below = -below - 1;
    } else {
      while (below > 0 && sorted[below - 1] == value) {
        below--;
      }
    }
    return (double) below / (sorted.length - 1);
  }

  private static double clamp(double value) {
    return Math.max(0, Math.min(1, value));
  }

  private static double round(double value) {
    return Math.round(value * 10) / 10.0;
  }

  private record Candidate(
      Product product, Snapshot latest, Double realDiscount, double reportedDiscount,
      double salesPerDay, double earning) {}
}
