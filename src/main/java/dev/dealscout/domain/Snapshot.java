package dev.dealscout.domain;

import java.time.Instant;

/** What a product looked like at one collection run. */
public record Snapshot(
    Instant at,
    double price,
    long totalSales,
    double rating,
    double commissionRate,
    double reportedDiscountRate) {}
