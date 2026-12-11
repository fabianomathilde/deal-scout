package dev.dealscout.adapter.out.notification;

import dev.dealscout.application.port.out.ReviewNotifier;
import dev.dealscout.domain.Category;
import dev.dealscout.domain.scoring.ScoredOffer;
import java.io.PrintStream;
import java.util.List;

/** Prints the review message. Used when no Telegram bot is configured. */
public class ConsoleNotifier implements ReviewNotifier {

  private final PrintStream out;

  public ConsoleNotifier(PrintStream out) {
    this.out = out;
  }

  @Override
  public void send(Category category, List<ScoredOffer> offers) {
    if (!offers.isEmpty()) {
      out.println(MessageFormatter.format(category, offers));
    }
  }
}
