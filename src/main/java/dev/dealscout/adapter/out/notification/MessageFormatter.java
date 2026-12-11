package dev.dealscout.adapter.out.notification;

import dev.dealscout.domain.Category;
import dev.dealscout.application.port.out.ReviewItem;
import dev.dealscout.domain.scoring.ScoredOffer;
import java.util.List;
import java.util.Locale;

/** Plain-text review summary, one block per offer, sent before the posts themselves. */
public final class MessageFormatter {

  private MessageFormatter() {}

  public static String summary(Category category, List<ReviewItem> items) {
    return format(category, items.stream().map(ReviewItem::offer).toList());
  }

  public static String format(Category category, List<ScoredOffer> offers) {
    StringBuilder text = new StringBuilder();
    text.append(category.label()).append(": top ").append(offers.size()).append(" offers\n");
    int rank = 1;
    for (ScoredOffer offer : offers) {
      text.append('\n').append(rank++).append(". ").append(offer.product().name()).append('\n');
      text.append(String.format(Locale.ROOT, "   R$ %.2f", offer.price()));
      if (offer.realDiscount() != null) {
        text.append(String.format(Locale.ROOT, " | %.0f%% below 30-day median", offer.realDiscount() * 100));
      } else if (offer.reportedDiscount() > 0) {
        text.append(String.format(Locale.ROOT, " | %.0f%% off (reported)", offer.reportedDiscount() * 100));
      }
      text.append('\n');
      text.append(String.format(Locale.ROOT, "   score %.1f | ~%.0f sales/day | earns R$ %.2f per sale%n",
          offer.score(), offer.salesPerDay(), offer.earningPerSale()));
      String link = offer.product().affiliateUrl() != null
          ? offer.product().affiliateUrl()
          : offer.product().productUrl();
      if (link != null) {
        text.append("   ").append(link).append('\n');
      }
    }
    return text.toString();
  }
}
