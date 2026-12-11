package dev.dealscout.adapter.out.notification;

import dev.dealscout.application.port.out.ReviewNotifier;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.dealscout.domain.Category;
import dev.dealscout.domain.scoring.ScoredOffer;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

/** Sends the review message to a private Telegram chat through the Bot API. */
public class TelegramNotifier implements ReviewNotifier {

  static final int MAX_MESSAGE_LENGTH = 4000;

  private final HttpClient http;
  private final URI sendMessage;
  private final String chatId;
  private final ObjectMapper mapper = new ObjectMapper();

  public TelegramNotifier(String botToken, String chatId) {
    this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
        "https://api.telegram.org", botToken, chatId);
  }

  TelegramNotifier(HttpClient http, String baseUrl, String botToken, String chatId) {
    this.http = http;
    this.sendMessage = URI.create(baseUrl + "/bot" + botToken + "/sendMessage");
    this.chatId = chatId;
  }

  @Override
  public void send(Category category, List<ScoredOffer> offers) {
    if (offers.isEmpty()) {
      return;
    }
    String text = MessageFormatter.format(category, offers);
    if (text.length() > MAX_MESSAGE_LENGTH) {
      text = text.substring(0, MAX_MESSAGE_LENGTH - 3) + "...";
    }
    ObjectNode body = mapper.createObjectNode()
        .put("chat_id", chatId)
        .put("text", text)
        .put("disable_web_page_preview", true);
    try {
      HttpRequest request = HttpRequest.newBuilder(sendMessage)
          .timeout(Duration.ofSeconds(20))
          .header("Content-Type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
          .build();
      HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() != 200) {
        // The token is part of the URL, so it is never included in the error.
        throw new IllegalStateException("Telegram sendMessage failed with HTTP " + response.statusCode());
      }
    } catch (IOException e) {
      throw new IllegalStateException("Telegram sendMessage failed: " + e.getClass().getSimpleName(), e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while sending to Telegram", e);
    }
  }
}
