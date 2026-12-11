package dev.dealscout.adapter.out.shopee;

import java.util.List;

/** The calls the collector needs from the Shopee Affiliate API. */
public interface ShopeeApi {

  List<ShopeeOffer> searchByKeyword(String keyword, int sortType, int page, int limit);

  List<ShopeeOffer> searchByCategory(long categoryId, int sortType, int page, int limit);

  String shortLink(String originUrl, List<String> subIds);
}
