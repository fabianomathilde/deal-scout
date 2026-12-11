package dev.dealscout.notify;

import dev.dealscout.config.CategoryConfig;
import dev.dealscout.scoring.ScoredOffer;
import java.util.List;

/** Sends the best offers of a category to a person for review before anything is published. */
public interface Notifier {

  void send(CategoryConfig category, List<ScoredOffer> offers);
}
