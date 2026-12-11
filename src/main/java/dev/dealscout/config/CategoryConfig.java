package dev.dealscout.config;

import java.util.List;

/**
 * How one category is collected and judged.
 *
 * @param key short id used in storage and tracking tags, e.g. "home"
 * @param label name shown in notifications
 * @param keywords search terms sent to the marketplace
 * @param shopeeCategoryIds Shopee category ids to collect in addition to keywords
 * @param minTotalSales offers with fewer total sales are dropped
 * @param minRating offers rated below this are dropped
 * @param minEarning minimum expected earning per sale, in BRL
 * @param topN how many offers to send per run
 * @param weights score weights
 */
public record CategoryConfig(
    String key,
    String label,
    List<String> keywords,
    List<Long> shopeeCategoryIds,
    long minTotalSales,
    double minRating,
    double minEarning,
    int topN,
    Weights weights) {

  public CategoryConfig {
    keywords = keywords == null ? List.of() : List.copyOf(keywords);
    shopeeCategoryIds = shopeeCategoryIds == null ? List.of() : List.copyOf(shopeeCategoryIds);
    if (weights == null) {
      throw new IllegalArgumentException("Category " + key + " has no weights");
    }
    if (Math.abs(weights.sum() - 1.0) > 0.001) {
      throw new IllegalArgumentException("Weights of category " + key + " must add up to 1");
    }
  }
}
