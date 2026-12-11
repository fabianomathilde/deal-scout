package dev.dealscout.domain.post;

import static dev.dealscout.TestData.NOW;
import static dev.dealscout.TestData.category;
import static dev.dealscout.TestData.withHistory;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.dealscout.domain.Product;
import dev.dealscout.domain.Snapshot;
import dev.dealscout.domain.scoring.ScoredOffer;
import org.junit.jupiter.api.Test;

class PostComposerTest {

  private final PostComposer composer = new PostComposer(new PostTemplate(
      "MENOR PREÇO DOS ÚLTIMOS 30 DIAS", "🔥 De *{from}* por *{to}*", "🔥 Por *{to}*", "🛒 {link}",
      "📲 Link do grupo de ofertas:", 40));

  @Test
  void writesThePostInTheSharedLayout() {
    Product product = withHistory("1", 10, 279.99, 179, 2000);
    product.name("Tênis de Corrida Leve");
    product.imageUrl("https://img.example/1");
    product.affiliateUrl("https://s.example/abc");
    ScoredOffer offer = new ScoredOffer(product, 80, 179, 1 - 179 / 279.99, 0.36, 20, 10);

    Post post = composer.compose(category(), offer, "https://chat.example/home");

    assertEquals("""
        MENOR PREÇO DOS ÚLTIMOS 30 DIAS

        *Tênis de Corrida Leve*

        🔥 De *R$279,99* por *R$179*

        🛒 https://s.example/abc

        📲 Link do grupo de ofertas:
        https://chat.example/home""", post.text());
    assertEquals("https://img.example/1", post.imageUrl());
  }

  @Test
  void usesACategoryHookAndOnlyThePriceWithoutADiscount() {
    Product product = new Product("shopee", "2");
    product.name("Organizador de gaveta com divisórias ajustáveis para cozinha e escritório");
    product.productUrl("https://shopee.example/2");
    product.record(new Snapshot(NOW, 49.9, 1000, 4.8, 0.1, 0));
    ScoredOffer offer = new ScoredOffer(product, 50, 49.9, null, 0, 3, 5);

    String text = composer.compose(category(), offer, null).text();

    assertTrue(text.startsWith("ACHADINHO PRA CASA\n\n*Organizador de gaveta com divisórias…*"), text);
    assertTrue(text.contains("🔥 Por *R$49,90*"), text);
    assertTrue(text.endsWith("🛒 https://shopee.example/2"), text);
    assertFalse(text.contains("grupo"), text);
  }

  @Test
  void neverShowsATinyDiscountAsFromTo() {
    Product product = withHistory("3", 10, 100, 98, 2000);
    assertNull(PostComposer.usualPrice(new ScoredOffer(product, 1, 98, 0.02, 0.5, 1, 1)));
  }

  @Test
  void spotsTheLowestPriceOnlyWithEnoughHistory() {
    assertTrue(PostComposer.isLowestIn30Days(withHistory("4", 10, 100, 90, 2000)));
    assertFalse(PostComposer.isLowestIn30Days(withHistory("5", 10, 100, 100, 2000)));
    assertFalse(PostComposer.isLowestIn30Days(withHistory("6", 2, 100, 50, 2000)));
  }

  @Test
  void formatsBrazilianPrices() {
    assertEquals("R$179", PostComposer.price(179));
    assertEquals("R$279,99", PostComposer.price(279.99));
    assertEquals("R$1.299,90", PostComposer.price(1299.9));
  }
}
