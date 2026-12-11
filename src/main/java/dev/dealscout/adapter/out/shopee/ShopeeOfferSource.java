package dev.dealscout.adapter.out.shopee;

import dev.dealscout.application.port.out.AffiliateLinks;
import dev.dealscout.application.port.out.OfferSource;
import dev.dealscout.domain.Category;
import dev.dealscout.domain.Offer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntFunction;
import java.util.logging.Logger;

/** Adapts the Shopee Affiliate API to the offer source and affiliate link ports. */
public class ShopeeOfferSource implements OfferSource, AffiliateLinks {

  public static final String SOURCE = "shopee";
  static final int PAGE_SIZE = 50;
  private static final Logger LOG = Logger.getLogger(ShopeeOfferSource.class.getName());

  private final ShopeeApi api;
  private final int pagesPerQuery;

  public ShopeeOfferSource(ShopeeApi api, int pagesPerQuery) {
    this.api = api;
    this.pagesPerQuery = Math.max(1, pagesPerQuery);
  }

  @Override
  public String source() {
    return SOURCE;
  }

  @Override
  public List<Offer> fetch(Category category) {
    Map<Long, ShopeeOffer> offers = new LinkedHashMap<>();
    for (int page = 1; page <= pagesPerQuery; page++) {
      for (String keyword : category.keywords()) {
        addAll(offers, category, "keyword " + keyword, page,
            p -> api.searchByKeyword(keyword, ShopeeClient.SORT_BY_SALES, p, PAGE_SIZE));
      }
      for (Long categoryId : category.categoryIds(SOURCE)) {
        addAll(offers, category, "category " + categoryId, page,
            p -> api.searchByCategory(categoryId, ShopeeClient.SORT_BY_SALES, p, PAGE_SIZE));
      }
    }
    List<Offer> result = new ArrayList<>(offers.size());
    for (ShopeeOffer offer : offers.values()) {
      result.add(toOffer(offer));
    }
    return result;
  }

  @Override
  public Optional<String> affiliateLink(String productUrl, List<String> trackingTags) {
    try {
      return Optional.ofNullable(api.shortLink(productUrl, trackingTags));
    } catch (ShopeeApiException e) {
      LOG.warning(() -> "short link failed with code " + e.code());
      return Optional.empty();
    }
  }

  static Offer toOffer(ShopeeOffer o) {
    return new Offer(SOURCE, String.valueOf(o.itemId()), o.productName(), o.price(),
        o.commissionRate(), o.sales(), o.ratingStar(), o.priceDiscountRate(), o.imageUrl(),
        o.offerLink() != null ? o.offerLink() : o.productLink(), o.shopName(), o.officialShop(),
        o.periodEndTime());
  }

  private void addAll(Map<Long, ShopeeOffer> offers, Category category, String query, int page,
      IntFunction<List<ShopeeOffer>> call) {
    try {
      for (ShopeeOffer offer : call.apply(page)) {
        offers.putIfAbsent(offer.itemId(), offer);
      }
    } catch (ShopeeApiException e) {
      LOG.warning(() -> category.key() + ": " + query + " failed with code " + e.code());
    }
  }
}
