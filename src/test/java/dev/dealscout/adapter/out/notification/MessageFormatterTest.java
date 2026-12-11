package dev.dealscout.adapter.out.notification;

import static dev.dealscout.TestData.category;
import static dev.dealscout.TestData.withHistory;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dealscout.domain.Product;
import dev.dealscout.domain.scoring.ScoredOffer;
import java.util.List;
import org.junit.jupiter.api.Test;

class MessageFormatterTest {

  @Test
  void showsPriceDiscountAndLink() {
    Product product = withHistory("1", 10, 100, 80, 2000);
    product.affiliateUrl("https://s.example/abc");
    ScoredOffer offer = new ScoredOffer(product, 81.5, 80, 0.2, 0, 20, 6.4);

    String text = MessageFormatter.format(category(), List.of(offer));

    assertTrue(text.startsWith("Home: top 1 offers"), text);
    assertTrue(text.contains("R$ 80.00 | 20% below 30-day median"), text);
    assertTrue(text.contains("score 81.5"), text);
    assertTrue(text.contains("https://s.example/abc"), text);
  }
}
