package dev.dealscout.job;

import dev.dealscout.config.CategoryConfig;
import dev.dealscout.domain.Product;
import dev.dealscout.domain.Snapshot;
import dev.dealscout.notify.Notifier;
import dev.dealscout.scoring.ScoredOffer;
import dev.dealscout.scoring.Scorer;
import dev.dealscout.shopee.ShopeeApi;
import dev.dealscout.shopee.ShopeeApiException;
import dev.dealscout.shopee.ShopeeClient;
import dev.dealscout.shopee.ShopeeOffer;
import dev.dealscout.store.ProductStore;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.logging.Logger;

/**
 * One collection run: fetch offers for every category, record a snapshot per product, score them,
 * and send the best ones for review.
 */
public class CollectJob {

  public static final String SOURCE = "shopee";
  static final int PAGE_SIZE = 50;
  private static final Logger LOG = Logger.getLogger(CollectJob.class.getName());

  private final ShopeeApi shopee;
  private final ProductStore store;
  private final Notifier notifier;
  private final Clock clock;
  private final String trackingTag;
  private final int pagesPerQuery;

  public CollectJob(ShopeeApi shopee, ProductStore store, Notifier notifier, Clock clock,
      String trackingTag, int pagesPerQuery) {
    this.shopee = shopee;
    this.store = store;
    this.notifier = notifier;
    this.clock = clock;
    this.trackingTag = trackingTag;
    this.pagesPerQuery = Math.max(1, pagesPerQuery);
  }

  /** Runs every category and returns the offers sent for review, by category key. */
  public Map<String, List<ScoredOffer>> run(List<CategoryConfig> categories) {
    Map<String, List<ScoredOffer>> sent = new LinkedHashMap<>();
    for (CategoryConfig category : categories) {
      sent.put(category.key(), runCategory(category));
    }
    return sent;
  }

  List<ScoredOffer> runCategory(CategoryConfig category) {
    Instant now = clock.instant();
    Map<Long, ShopeeOffer> offers = fetch(category);
    if (offers.isEmpty()) {
      LOG.warning(() -> category.key() + ": no offers returned");
      return List.of();
    }

    List<String> ids = offers.keySet().stream().map(itemId -> SOURCE + "_" + itemId).toList();
    Map<String, Product> known = store.findAll(ids);
    List<Product> products = new ArrayList<>();
    for (ShopeeOffer offer : offers.values()) {
      Product product = known.computeIfAbsent(SOURCE + "_" + offer.itemId(),
          id -> new Product(SOURCE, String.valueOf(offer.itemId())));
      apply(product, offer, category, now);
      products.add(product);
    }

    Scorer scorer = new Scorer(clock);
    List<ScoredOffer> ranked = scorer.rank(category, products);
    List<ScoredOffer> top = ranked.subList(0, Math.min(category.topN(), ranked.size()));
    for (ScoredOffer offer : top) {
      Product product = offer.product();
      if (product.affiliateUrl() == null && product.productUrl() != null) {
        product.affiliateUrl(shortLinkOrNull(product.productUrl(), category));
      }
    }

    boolean notified = false;
    try {
      notifier.send(category, top);
      notified = true;
    } catch (RuntimeException e) {
      // Keep the snapshots even when the review message fails; the offers stay eligible.
      LOG.warning(() -> category.key() + ": notification failed: " + e.getMessage());
    }
    if (notified) {
      for (ScoredOffer offer : top) {
        offer.product().lastNotifiedAt(now);
      }
    }
    store.saveAll(products);

    int sentCount = notified ? top.size() : 0;
    LOG.info(() -> String.format("%s: %d offers, %d passed, %d sent, rejected %s",
        category.key(), products.size(), ranked.size(), sentCount, scorer.lastRejections()));
    return notified ? top : List.of();
  }

  private Map<Long, ShopeeOffer> fetch(CategoryConfig category) {
    Map<Long, ShopeeOffer> offers = new LinkedHashMap<>();
    for (int page = 1; page <= pagesPerQuery; page++) {
      for (String keyword : category.keywords()) {
        addAll(offers, category, "keyword " + keyword, page,
            p -> shopee.searchByKeyword(keyword, ShopeeClient.SORT_BY_SALES, p, PAGE_SIZE));
      }
      for (Long categoryId : category.shopeeCategoryIds()) {
        addAll(offers, category, "category " + categoryId, page,
            p -> shopee.searchByCategory(categoryId, ShopeeClient.SORT_BY_SALES, p, PAGE_SIZE));
      }
    }
    return offers;
  }

  private void addAll(Map<Long, ShopeeOffer> offers, CategoryConfig category, String query, int page,
      IntFunction<List<ShopeeOffer>> call) {
    try {
      for (ShopeeOffer offer : call.apply(page)) {
        offers.putIfAbsent(offer.itemId(), offer);
      }
    } catch (ShopeeApiException e) {
      LOG.warning(() -> category.key() + ": " + query + " failed with code " + e.code());
    }
  }

  private void apply(Product product, ShopeeOffer offer, CategoryConfig category, Instant now) {
    product.name(offer.productName());
    product.category(category.key());
    product.productUrl(offer.offerLink() != null ? offer.offerLink() : offer.productLink());
    product.imageUrl(offer.imageUrl());
    product.shopName(offer.shopName());
    product.officialShop(offer.officialShop());
    product.offerEndsAt(offer.periodEndTime());
    product.record(new Snapshot(now, offer.price(), offer.sales(), offer.ratingStar(),
        offer.commissionRate(), offer.priceDiscountRate()));
  }

  private String shortLinkOrNull(String url, CategoryConfig category) {
    try {
      return shopee.shortLink(url, List.of(trackingTag, category.key()));
    } catch (ShopeeApiException e) {
      LOG.warning(() -> "short link failed with code " + e.code());
      return null;
    }
  }
}
