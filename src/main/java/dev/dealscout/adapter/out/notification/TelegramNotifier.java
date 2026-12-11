package dev.dealscout.adapter.out.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.dealscout.application.port.out.ReviewItem;
import dev.dealscout.application.port.out.ReviewNotifier;
import dev.dealscout.domain.Category;
import dev.dealscout.domain.post.Post;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.logging.Logger;

/**
 * Sends the review to a private Telegram chat through the Bot API: a summary first, then one
 * message per offer with the product picture and the post text as its caption, ready to forward
 * or copy. Text is sent without parse mode, so WhatsApp's *bold* markers arrive untouched.
 */
public class TelegramNotifier implements ReviewNotifier {

  static final int MAX_MESSAGE_LENGTH = 4000;
  static final int MAX_CAPTION_LENGTH = 1024;
  private static final Logger LOG = Logger.getLogger(TelegramNotifier.class.getName());

  private final HttpClient http;
  private final String baseUrl;
  private final String chatId;
  private final ObjectMapper mapper = new ObjectMapper();

  public TelegramNotifier(String botToken, String chatId) {
    this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
        "https://api.telegram.org", botToken, chatId);
  }

  TelegramNotifier(HttpClient http, String apiUrl, String botToken, String chatId) {
    this.http = http;
    this.baseUrl = apiUrl + "/bot" + botToken + "/";
    this.chatId = chatId;
  }

  @Override
  public void send(Category category, List<ReviewItem> items) {
    if (items.isEmpty()) {
      return;
    }
    sendMessage(truncate(MessageFormatter.summary(category, items), MAX_MESSAGE_LENGTH));
    for (ReviewItem item : items) {
      sendPost(item.post());
    }
  }

  private void sendPost(Post post) {
    if (post.imageUrl() != null && post.text().length() <= MAX_CAPTION_LENGTH) {
      ObjectNode body = mapper.createObjectNode()
          .put("chat_id", chatId)
          .put("photo", post.imageUrl())
          .put("caption", post.text());
      int status = call("sendPhoto", body);
      if (status == 200) {
        return;
      }
      // Telegram could not fetch the picture: send the text alone so the post is not lost.
      LOG.warning(() -> "sendPhoto failed with HTTP " + status + ", sending text only");
    }
    sendMessage(truncate(post.text(), MAX_MESSAGE_LENGTH));
  }

  private void sendMessage(String text) {
    ObjectNode body = mapper.createObjectNode()
        .put("chat_id", chatId)
        .put("text", text)
        .put("disable_web_page_preview", true);
    int status = call("sendMessage", body);
    if (status != 200) {
      // The token is part of the URL, so it is never included in the error.
      throw new IllegalStateException("Telegram sendMessage failed with HTTP " + status);
    }
  }

  private int call(String method, ObjectNode body) {
    try {
      HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + method))
          .timeout(Duration.ofSeconds(20))
          .header("Content-Type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
          .build();
      return http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
    } catch (IOException e) {
      throw new IllegalStateException("Telegram " + method + " failed: " + e.getClass().getSimpleName());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while sending to Telegram");
    }
  }

  private static String truncate(String text, int max) {
    return text.length() <= max ? text : text.substring(0, max - 3) + "...";
  }
}
