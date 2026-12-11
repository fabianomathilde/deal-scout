package dev.dealscout.adapter.out.shopee;

import java.time.Instant;

/** One product offer as returned by productOfferV2. Rates are fractions: 0.08 means 8%. */
public record ShopeeOffer(
    long itemId,
    String productName,
    double price,
    double commissionRate,
    long sales,
    double ratingStar,
    double priceDiscountRate,
    String imageUrl,
    String productLink,
    String offerLink,
    String shopName,
    boolean officialShop,
    Instant periodEndTime) {}
