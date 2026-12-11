package dev.dealscout.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.dealscout.domain.Category;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CategoryLoaderTest {

  @Test
  void loadsTheBundledCategories() {
    List<Category> categories = CategoryLoader.load(null);
    assertEquals(List.of("home", "tech"), categories.stream().map(Category::key).toList());
    for (Category category : categories) {
      assertFalse(category.keywords().isEmpty());
      assertEquals(1.0, category.weights().sum(), 1e-9);
    }
  }

  @Test
  void requiresShopeeCredentials() {
    assertThrows(IllegalStateException.class, () -> Settings.from(Map.of("SHOPEE_APP_ID", "1")));
    Settings settings = Settings.from(Map.of("SHOPEE_APP_ID", "1", "SHOPEE_APP_SECRET", "x"));
    assertEquals("firestore", settings.store());
    assertFalse(settings.telegramEnabled());
  }

  @Test
  void loadsTheBundledPostTemplate() {
    assertEquals("🛒 {link}", CategoryLoader.loadPostTemplate(null).link());
  }

  @Test
  void parsesInviteLinksPerCategory() {
    assertEquals(Map.of("home", "https://a.example/x", "tech", "https://b.example/y"),
        Settings.parseInviteLinks("home=https://a.example/x, tech=https://b.example/y"));
    assertThrows(IllegalStateException.class, () -> Settings.parseInviteLinks("home"));
  }
}
