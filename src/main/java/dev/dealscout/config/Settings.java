package dev.dealscout.config;

import java.nio.file.Path;
import java.util.LinkedHashMap;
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
    int pagesPerQuery,
    String postTemplateFile,
    Map<String, String> inviteLinks) {

  public static final String DEFAULT_SHOPEE_ENDPOINT = "https://open-api.affiliate.shopee.com.br/graphql";

  /** Environment variables, completed by a {@code .env} file in the working directory if present. */
  public static Settings fromEnvironment() {
    return from(DotEnv.merge(Path.of(".env"), System.getenv()));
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
        Integer.parseInt(env.getOrDefault("PAGES_PER_QUERY", "1")),
        env.get("POST_TEMPLATE_FILE"),
        parseInviteLinks(env.get("INVITE_LINKS")));
  }

  /** "home=https://a,tech=https://b" to a map of category key to invite link. */
  static Map<String, String> parseInviteLinks(String value) {
    Map<String, String> links = new LinkedHashMap<>();
    if (!notBlank(value)) {
      return links;
    }
    for (String entry : value.split(",")) {
      int eq = entry.indexOf('=');
      if (eq <= 0 || eq == entry.length() - 1) {
        throw new IllegalStateException("INVITE_LINKS entries must look like category=https://...");
      }
      links.put(entry.substring(0, eq).strip(), entry.substring(eq + 1).strip());
    }
    return links;
  }

  /** Never prints the secrets, in case settings end up in a log. */
  @Override
  public String toString() {
    return "Settings[store=" + store + ", endpoint=" + shopeeEndpoint + ", trackingTag=" + trackingTag
        + ", pagesPerQuery=" + pagesPerQuery + ", telegram=" + telegramEnabled() + "]";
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
