package dev.dealscout.domain;

import java.util.List;
import java.util.Map;

/**
 * How one category is collected and judged.
 *
 * @param key short id used in storage and tracking tags, e.g. "home"
 * @param label name shown in notifications
 * @param keywords search terms sent to every offer source
 * @param sourceCategories marketplace category ids to collect as well, by source ("shopee": [...])
 * @param minTotalSales offers with fewer total sales are dropped
 * @param minRating offers rated below this are dropped
 * @param minEarning minimum expected earning per sale, in BRL
 * @param topN how many offers to send per run
 * @param weights score weights
 * @param hooks headlines for posts of this category, picked per product
 */
public record Category(
    String key,
    String label,
    List<String> keywords,
    Map<String, List<Long>> sourceCategories,
    long minTotalSales,
    double minRating,
    double minEarning,
    int topN,
    Weights weights,
    List<String> hooks) {

  public Category {
    keywords = keywords == null ? List.of() : List.copyOf(keywords);
    sourceCategories = sourceCategories == null ? Map.of() : Map.copyOf(sourceCategories);
    hooks = hooks == null ? List.of() : List.copyOf(hooks);
    if (weights == null) {
      throw new IllegalArgumentException("Category " + key + " has no weights");
    }
    if (Math.abs(weights.sum() - 1.0) > 0.001) {
      throw new IllegalArgumentException("Weights of category " + key + " must add up to 1");
    }
  }

  /** Marketplace category ids of one source, or an empty list. */
  public List<Long> categoryIds(String source) {
    return sourceCategories.getOrDefault(source, List.of());
  }
}
