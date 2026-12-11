package dev.dealscout;

import com.google.cloud.firestore.FirestoreOptions;
import dev.dealscout.adapter.out.firestore.FirestoreProductRepository;
import dev.dealscout.adapter.out.memory.InMemoryProductRepository;
import dev.dealscout.adapter.out.notification.ConsoleNotifier;
import dev.dealscout.adapter.out.notification.TelegramNotifier;
import dev.dealscout.adapter.out.shopee.ShopeeClient;
import dev.dealscout.adapter.out.shopee.ShopeeOfferSource;
import dev.dealscout.application.CollectOffersService;
import dev.dealscout.application.port.in.CollectOffersUseCase;
import dev.dealscout.application.port.out.ProductRepository;
import dev.dealscout.application.port.out.ReviewNotifier;
import dev.dealscout.config.CategoryLoader;
import dev.dealscout.config.Settings;
import dev.dealscout.domain.Category;
import dev.dealscout.domain.post.PostComposer;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;

/**
 * Composition root and driving adapter of the batch job: wires the adapters to the use case,
 * runs one collection and exits, so it fits a scheduled Cloud Run job.
 */
public final class App {

  private App() {}

  public static void main(String[] args) throws Exception {
    Settings settings = Settings.fromEnvironment();
    List<Category> categories = CategoryLoader.load(settings.categoriesFile());

    ProductRepository products = switch (settings.store()) {
      case "memory" -> new InMemoryProductRepository();
      case "firestore" -> new FirestoreProductRepository(FirestoreOptions.getDefaultInstance().getService());
      default -> throw new IllegalArgumentException("STORE must be firestore or memory");
    };
    ReviewNotifier notifier = settings.telegramEnabled()
        ? new TelegramNotifier(settings.telegramBotToken(), settings.telegramChatId())
        : new ConsoleNotifier(new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8));
    ShopeeOfferSource shopee = new ShopeeOfferSource(
        new ShopeeClient(settings.shopeeEndpoint(), settings.shopeeAppId(), settings.shopeeAppSecret()),
        settings.pagesPerQuery());

    CollectOffersUseCase collect = new CollectOffersService(
        List.of(shopee), List.of(shopee), products, notifier, Clock.systemUTC(), settings.trackingTag(),
        new PostComposer(CategoryLoader.loadPostTemplate(settings.postTemplateFile())),
        settings.inviteLinks());
    collect.collect(categories);

    if (products instanceof AutoCloseable closeable) {
      closeable.close();
    }
  }
}
