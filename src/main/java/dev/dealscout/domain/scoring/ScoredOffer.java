package dev.dealscout.domain.scoring;

import dev.dealscout.domain.Product;

/**
 * A product that passed every filter, with its score from 0 to 100 and the signals behind it.
 *
 * @param realDiscount discount against the 30-day median, or null while the history is too short
 */
public record ScoredOffer(
    Product product,
    double score,
    double price,
    Double realDiscount,
    double reportedDiscount,
    double salesPerDay,
    double earningPerSale) {}
