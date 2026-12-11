package dev.dealscout.adapter.out.notification;

import dev.dealscout.application.port.out.ReviewItem;
import dev.dealscout.application.port.out.ReviewNotifier;
import dev.dealscout.domain.Category;
import java.io.PrintStream;
import java.util.List;

/** Prints the review summary and every post. Used when no Telegram bot is configured. */
public class ConsoleNotifier implements ReviewNotifier {

  private static final String SEPARATOR = "-".repeat(40);

  private final PrintStream out;

  public ConsoleNotifier(PrintStream out) {
    this.out = out;
  }

  @Override
  public void send(Category category, List<ReviewItem> items) {
    if (items.isEmpty()) {
      return;
    }
    out.println(MessageFormatter.summary(category, items));
    for (ReviewItem item : items) {
      out.println(SEPARATOR);
      if (item.post().imageUrl() != null) {
        out.println("[image] " + item.post().imageUrl());
      }
      out.println(item.post().text());
    }
    out.println(SEPARATOR);
  }
}
