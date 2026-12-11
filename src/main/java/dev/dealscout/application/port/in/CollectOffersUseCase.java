package dev.dealscout.application.port.in;

import dev.dealscout.domain.Category;
import dev.dealscout.domain.scoring.ScoredOffer;
import java.util.List;
import java.util.Map;

/** Driving port: one collection run over the given categories. */
public interface CollectOffersUseCase {

  /** Returns the offers sent for review, by category key. */
  Map<String, List<ScoredOffer>> collect(List<Category> categories);
}
