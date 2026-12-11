package dev.dealscout.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A product tracked across collection runs. The price and sales history lives inside the product
 * itself, so each run reads and writes exactly one record per product.
 */
public final class Product {

  public static final Duration HISTORY_WINDOW = Duration.ofDays(30);
  public static final int MAX_SNAPSHOTS = 400;

  private final String id;
  private final String source;
  private final String sourceItemId;
  private String name;
  private String category;
  private String productUrl;
  private String affiliateUrl;
  private String imageUrl;
  private String shopName;
  private boolean officialShop;
  private Instant offerEndsAt;
  private Instant lastNotifiedAt;
  private final List<Snapshot> snapshots = new ArrayList<>();

  public Product(String source, String sourceItemId) {
    this.source = source;
    this.sourceItemId = sourceItemId;
    this.id = idOf(source, sourceItemId);
  }

  public static String idOf(String source, String sourceItemId) {
    return source + "_" + sourceItemId;
  }

  /** Refreshes the descriptive fields from a new sighting of the offer and records a snapshot. */
  public void observe(Offer offer, String categoryKey, Instant at) {
    name = offer.name();
    category = categoryKey;
    productUrl = offer.productUrl();
    imageUrl = offer.imageUrl();
    shopName = offer.shopName();
    officialShop = offer.officialShop();
    offerEndsAt = offer.offerEndsAt();
    record(new Snapshot(at, offer.price(), offer.totalSales(), offer.rating(),
        offer.commissionRate(), offer.reportedDiscountRate()));
  }

  /** Adds a snapshot and drops the ones older than the history window. */
  public void record(Snapshot snapshot) {
    snapshots.add(snapshot);
    snapshots.sort(Comparator.comparing(Snapshot::at));
    Instant cutoff = snapshot.at().minus(HISTORY_WINDOW);
    snapshots.removeIf(s -> s.at().isBefore(cutoff));
    while (snapshots.size() > MAX_SNAPSHOTS) {
      snapshots.remove(0);
    }
  }

  public Snapshot latest() {
    return snapshots.isEmpty() ? null : snapshots.get(snapshots.size() - 1);
  }

  public List<Snapshot> snapshots() {
    return List.copyOf(snapshots);
  }

  public String id() { return id; }
  public String source() { return source; }
  public String sourceItemId() { return sourceItemId; }
  public String name() { return name; }
  public void name(String name) { this.name = name; }
  public String category() { return category; }
  public void category(String category) { this.category = category; }
  public String productUrl() { return productUrl; }
  public void productUrl(String productUrl) { this.productUrl = productUrl; }
  public String affiliateUrl() { return affiliateUrl; }
  public void affiliateUrl(String affiliateUrl) { this.affiliateUrl = affiliateUrl; }
  public String imageUrl() { return imageUrl; }
  public void imageUrl(String imageUrl) { this.imageUrl = imageUrl; }
  public String shopName() { return shopName; }
  public void shopName(String shopName) { this.shopName = shopName; }
  public boolean officialShop() { return officialShop; }
  public void officialShop(boolean officialShop) { this.officialShop = officialShop; }
  public Instant offerEndsAt() { return offerEndsAt; }
  public void offerEndsAt(Instant offerEndsAt) { this.offerEndsAt = offerEndsAt; }
  public Instant lastNotifiedAt() { return lastNotifiedAt; }
  public void lastNotifiedAt(Instant lastNotifiedAt) { this.lastNotifiedAt = lastNotifiedAt; }
}
