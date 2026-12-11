package dev.dealscout.domain.post;

import dev.dealscout.domain.Category;
import dev.dealscout.domain.Product;
import dev.dealscout.domain.Snapshot;
import dev.dealscout.domain.scoring.ScoredOffer;
import dev.dealscout.domain.scoring.Scorer;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Writes the post for an offer:
 *
 * <pre>
 * HEADLINE
 *
 * *Product name*
 *
 * 🔥 From *R$279,99* to *R$179*
 *
 * 🛒 link
 *
 * 📲 Invite label:
 * invite link
 * </pre>
 *
 * <p>The "from" price is the product's own 30-day median once there is enough history, so the
 * post never advertises an inflated list price. Before that, the marketplace's reported discount
 * is used, and with no discount only the current price is shown.
 */
public class PostComposer {

  private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
  private static final double MIN_DISCOUNT_SHOWN = 0.05;

  private final PostTemplate template;

  public PostComposer(PostTemplate template) {
    this.template = template;
  }

  /**
   * @param inviteLink link to the channel for this category, or null to leave the footer out
   */
  public Post compose(Category category, ScoredOffer offer, String inviteLink) {
    Product product = offer.product();
    List<String> blocks = new ArrayList<>();

    String headline = headline(category, product);
    if (headline != null) {
      blocks.add(headline);
    }
    blocks.add("*" + shorten(product.name()) + "*");

    Double from = usualPrice(offer);
    blocks.add(from == null
        ? template.priceOnly().replace("{to}", price(offer.price()))
        : template.priceFromTo().replace("{from}", price(from)).replace("{to}", price(offer.price())));

    String link = product.affiliateUrl() != null ? product.affiliateUrl() : product.productUrl();
    if (link != null) {
      blocks.add(template.link().replace("{link}", link));
    }
    if (inviteLink != null && !inviteLink.isBlank()) {
      blocks.add(template.inviteLabel() + "\n" + inviteLink);
    }
    return new Post(product.imageUrl(), String.join("\n\n", blocks));
  }

  String headline(Category category, Product product) {
    if (isLowestIn30Days(product)) {
      return template.lowestPriceHook();
    }
    List<String> hooks = category.hooks();
    if (hooks.isEmpty()) {
      return null;
    }
    // Stable per product, varied across products.
    return hooks.get(Math.floorMod(product.id().hashCode(), hooks.size()));
  }

  static boolean isLowestIn30Days(Product product) {
    if (!Scorer.hasEnoughHistory(product)) {
      return false;
    }
    List<Snapshot> snapshots = product.snapshots();
    Snapshot latest = snapshots.get(snapshots.size() - 1);
    return snapshots.stream()
        .filter(s -> s.at().isBefore(latest.at()))
        .allMatch(s -> latest.price() < s.price());
  }

  static Double usualPrice(ScoredOffer offer) {
    double discount;
    if (offer.realDiscount() != null) {
      discount = offer.realDiscount();
    } else {
      discount = offer.reportedDiscount();
    }
    if (discount < MIN_DISCOUNT_SHOWN || discount >= 1) {
      return null;
    }
    return BigDecimal.valueOf(offer.price() / (1 - discount))
        .setScale(2, RoundingMode.HALF_UP).doubleValue();
  }

  /** Brazilian currency: R$179, R$279,99, R$1.299,90. */
  static String price(double value) {
    DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(PT_BR);
    boolean whole = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().scale() <= 0;
    DecimalFormat format = new DecimalFormat(whole ? "#,##0" : "#,##0.00", symbols);
    format.setRoundingMode(RoundingMode.HALF_UP);
    return "R$" + format.format(value);
  }

  String shorten(String name) {
    String clean = name == null ? "" : name.strip().replaceAll("\\s+", " ");
    int max = template.maxNameLength();
    if (max <= 0 || clean.length() <= max) {
      return clean;
    }
    int cut = clean.lastIndexOf(' ', max);
    return (cut > max / 2 ? clean.substring(0, cut) : clean.substring(0, max)).strip() + "…";
  }
}
