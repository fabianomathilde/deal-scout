package dev.dealscout.notify;

import dev.dealscout.config.CategoryConfig;
import dev.dealscout.scoring.ScoredOffer;
import java.io.PrintStream;
import java.util.List;

/** Prints the review message. Used when no Telegram bot is configured. */
public class ConsoleNotifier implements Notifier {

  private final PrintStream out;

  public ConsoleNotifier(PrintStream out) {
    this.out = out;
  }

  @Override
  public void send(CategoryConfig category, List<ScoredOffer> offers) {
    if (!offers.isEmpty()) {
      out.println(MessageFormatter.format(category, offers));
    }
  }
}
