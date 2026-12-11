package dev.dealscout.application.port.out;

import dev.dealscout.domain.Category;
import dev.dealscout.domain.scoring.ScoredOffer;
import java.util.List;

/** Sends the best offers of a category to a person for review before anything is published. */
public interface ReviewNotifier {

  void send(Category category, List<ScoredOffer> offers);
}
