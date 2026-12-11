package dev.dealscout.application;

import dev.dealscout.application.port.in.CollectOffersUseCase;
import dev.dealscout.application.port.out.AffiliateLinks;
import dev.dealscout.application.port.out.OfferSource;
import dev.dealscout.application.port.out.ProductRepository;
import dev.dealscout.application.port.out.ReviewItem;
import dev.dealscout.application.port.out.ReviewNotifier;
import dev.dealscout.domain.Category;
import dev.dealscout.domain.Offer;
import dev.dealscout.domain.Product;
import dev.dealscout.domain.post.PostComposer;
import dev.dealscout.domain.scoring.ScoredOffer;
import dev.dealscout.domain.scoring.Scorer;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * One collection run: fetch offers from every source, record a snapshot per product, score them,
 * and send the best ones of each category for review.
 */
public class CollectOffersService implements CollectOffersUseCase {

  private static final Logger LOG = Logger.getLogger(CollectOffersService.class.getName());

  private final List<OfferSource> sources;
  private final Map<String, AffiliateLinks> affiliateLinks;
  private final ProductRepository products;
  private final ReviewNotifier notifier;
  private final Clock clock;
  private final String trackingTag;
  private final PostComposer posts;
  private final Map<String, String> inviteLinks;

  /**
   * @param inviteLinks channel invite link by category key, added to the end of each post
   */
  public CollectOffersService(List<OfferSource> sources, List<AffiliateLinks> affiliateLinks,
      ProductRepository products, ReviewNotifier notifier, Clock clock, String trackingTag,
      PostComposer posts, Map<String, String> inviteLinks) {
    this.sources = List.copyOf(sources);
    this.affiliateLinks = affiliateLinks.stream()
        .collect(Collectors.toMap(AffiliateLinks::source, Function.identity()));
    this.products = products;
    this.notifier = notifier;
    this.clock = clock;
    this.trackingTag = trackingTag;
    this.posts = posts;
    this.inviteLinks = Map.copyOf(inviteLinks);
  }

  @Override
  public Map<String, List<ScoredOffer>> collect(List<Category> categories) {
    Map<String, List<ScoredOffer>> sent = new LinkedHashMap<>();
    for (Category category : categories) {
      sent.put(category.key(), collect(category));
    }
    return sent;
  }

  List<ScoredOffer> collect(Category category) {
    Instant now = clock.instant();
    Map<String, Offer> offers = fetch(category);
    if (offers.isEmpty()) {
      LOG.warning(() -> category.key() + ": no offers returned");
      return List.of();
    }

    Map<String, Product> known = products.findAll(offers.keySet());
    List<Product> seen = new ArrayList<>(offers.size());
    for (Offer offer : offers.values()) {
      Product product = known.computeIfAbsent(offer.productId(),
          id -> new Product(offer.source(), offer.sourceItemId()));
      product.observe(offer, category.key(), now);
      seen.add(product);
    }

    Scorer scorer = new Scorer(clock);
    List<ScoredOffer> ranked = scorer.rank(category, seen);
    List<ScoredOffer> top = ranked.subList(0, Math.min(category.topN(), ranked.size()));
    for (ScoredOffer offer : top) {
      addAffiliateLink(offer.product(), category);
    }

    boolean notified = false;
    try {
      List<ReviewItem> items = top.stream()
          .map(offer -> new ReviewItem(offer, posts.compose(category, offer, inviteLinks.get(category.key()))))
          .toList();
      notifier.send(category, items);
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
    products.saveAll(seen);

    int sentCount = notified ? top.size() : 0;
    LOG.info(() -> String.format("%s: %d offers, %d passed, %d sent, rejected %s",
        category.key(), seen.size(), ranked.size(), sentCount, scorer.lastRejections()));
    return notified ? List.copyOf(top) : List.of();
  }

  private Map<String, Offer> fetch(Category category) {
    Map<String, Offer> offers = new LinkedHashMap<>();
    for (OfferSource source : sources) {
      try {
        for (Offer offer : source.fetch(category)) {
          offers.putIfAbsent(offer.productId(), offer);
        }
      } catch (RuntimeException e) {
        LOG.warning(() -> category.key() + ": source " + source.source() + " failed: " + e.getMessage());
      }
    }
    return offers;
  }

  private void addAffiliateLink(Product product, Category category) {
    AffiliateLinks links = affiliateLinks.get(product.source());
    if (product.affiliateUrl() == null && product.productUrl() != null && links != null) {
      links.affiliateLink(product.productUrl(), List.of(trackingTag, category.key()))
          .ifPresent(product::affiliateUrl);
    }
  }
}
