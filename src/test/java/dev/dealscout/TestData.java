package dev.dealscout;

import dev.dealscout.domain.Category;
import dev.dealscout.domain.Weights;
import dev.dealscout.domain.Product;
import dev.dealscout.domain.Snapshot;
import dev.dealscout.domain.Offer;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Shared fixtures for tests. */
public final class TestData {

  public static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");

  private TestData() {}

  public static Category category() {
    return new Category("home", "Home", List.of("air fryer"), Map.of(), 300, 4.5, 1.0, 3,
        new Weights(0.25, 0.30, 0.25, 0.10, 0.10), List.of("ACHADINHO PRA CASA"));
  }

  public static Snapshot snapshot(Instant at, double price, long sales) {
    return new Snapshot(at, price, sales, 4.8, 0.08, 0);
  }

  /** A product with one snapshot a day for the given number of days, ending now at nowPrice. */
  public static Product withHistory(String id, int days, double usualPrice, double nowPrice, long sales) {
    Product product = new Product("shopee", id);
    product.name("Product " + id);
    product.productUrl("https://shopee.example/" + id);
    for (int d = days; d >= 1; d--) {
      product.record(snapshot(NOW.minus(Duration.ofDays(d)), usualPrice, sales - d * 20L));
    }
    product.record(snapshot(NOW, nowPrice, sales));
    return product;
  }

  public static Offer offer(long itemId, double price, long sales, double rating, double discount) {
    return new Offer("shopee", String.valueOf(itemId), "Item " + itemId, price, 0.10, sales, rating,
        discount, "https://img.example/" + itemId, "https://shopee.example/o/" + itemId, "Shop",
        false, null);
  }
}
