package dev.dealscout.domain;

import java.time.Instant;

/**
 * One product offer as seen in a marketplace at collection time, independent of the marketplace.
 * Rates are fractions: 0.08 means 8%.
 *
 * @param source marketplace id, e.g. "shopee"
 * @param offerEndsAt end of a time-limited offer, or null
 */
public record Offer(
    String source,
    String sourceItemId,
    String name,
    double price,
    double commissionRate,
    long totalSales,
    double rating,
    double reportedDiscountRate,
    String imageUrl,
    String productUrl,
    String shopName,
    boolean officialShop,
    Instant offerEndsAt) {

  public String productId() {
    return Product.idOf(source, sourceItemId);
  }
}
