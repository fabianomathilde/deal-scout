package dev.dealscout;

import com.google.cloud.firestore.FirestoreOptions;
import dev.dealscout.config.CategoryConfig;
import dev.dealscout.config.CategoryLoader;
import dev.dealscout.config.Settings;
import dev.dealscout.job.CollectJob;
import dev.dealscout.notify.ConsoleNotifier;
import dev.dealscout.notify.Notifier;
import dev.dealscout.notify.TelegramNotifier;
import dev.dealscout.shopee.ShopeeClient;
import dev.dealscout.store.FirestoreProductStore;
import dev.dealscout.store.InMemoryProductStore;
import dev.dealscout.store.ProductStore;
import java.time.Clock;
import java.util.List;

/** Entry point of the collection job. Runs once and exits, so it fits a scheduled Cloud Run job. */
public final class App {

  private App() {}

  public static void main(String[] args) throws Exception {
    Settings settings = Settings.fromEnvironment();
    List<CategoryConfig> categories = CategoryLoader.load(settings.categoriesFile());

    ProductStore store = switch (settings.store()) {
      case "memory" -> new InMemoryProductStore();
      case "firestore" -> new FirestoreProductStore(FirestoreOptions.getDefaultInstance().getService());
      default -> throw new IllegalArgumentException("STORE must be firestore or memory");
    };
    Notifier notifier = settings.telegramEnabled()
        ? new TelegramNotifier(settings.telegramBotToken(), settings.telegramChatId())
        : new ConsoleNotifier(System.out);
    ShopeeClient shopee = new ShopeeClient(
        settings.shopeeEndpoint(), settings.shopeeAppId(), settings.shopeeAppSecret());

    new CollectJob(shopee, store, notifier, Clock.systemUTC(), settings.trackingTag(),
        settings.pagesPerQuery()).run(categories);

    if (store instanceof AutoCloseable closeable) {
      closeable.close();
    }
  }
}
