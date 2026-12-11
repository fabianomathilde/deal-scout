package dev.dealscout.application.port.out;

import dev.dealscout.domain.Category;
import java.util.List;

/** Driven port: sends the best offers of a category to a person for review before anything is published. */
public interface ReviewNotifier {

  void send(Category category, List<ReviewItem> items);
}
