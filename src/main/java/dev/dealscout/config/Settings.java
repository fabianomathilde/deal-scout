package dev.dealscout.config;

import java.util.Map;

/** Runtime settings, read from environment variables. Secrets never live in the repository. */
public record Settings(
    String shopeeAppId,
    String shopeeAppSecret,
    String shopeeEndpoint,
    String store,
    String telegramBotToken,
    String telegramChatId,
    String trackingTag,
    String categoriesFile,
    int pagesPerQuery) {

  public static final String DEFAULT_SHOPEE_ENDPOINT = "https://open-api.affiliate.shopee.com.br/graphql";

  public static Settings fromEnvironment() {
    return from(System.getenv());
  }

  public static Settings from(Map<String, String> env) {
    return new Settings(
        require(env, "SHOPEE_APP_ID"),
        require(env, "SHOPEE_APP_SECRET"),
        env.getOrDefault("SHOPEE_ENDPOINT", DEFAULT_SHOPEE_ENDPOINT),
        env.getOrDefault("STORE", "firestore"),
        env.get("TELEGRAM_BOT_TOKEN"),
        env.get("TELEGRAM_CHAT_ID"),
        env.getOrDefault("TRACKING_TAG", "review"),
        env.get("CATEGORIES_FILE"),
        Integer.parseInt(env.getOrDefault("PAGES_PER_QUERY", "1")));
  }

  public boolean telegramEnabled() {
    return notBlank(telegramBotToken) && notBlank(telegramChatId);
  }

  private static String require(Map<String, String> env, String name) {
    String value = env.get(name);
    if (!notBlank(value)) {
      throw new IllegalStateException("Missing environment variable " + name);
    }
    return value;
  }

  private static boolean notBlank(String value) {
    return value != null && !value.isBlank();
  }
}
