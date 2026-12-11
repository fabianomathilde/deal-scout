package dev.dealscout.adapter.out.notification;

import static dev.dealscout.TestData.category;
import static dev.dealscout.TestData.withHistory;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import dev.dealscout.application.port.out.ReviewItem;
import dev.dealscout.domain.post.Post;
import dev.dealscout.domain.scoring.ScoredOffer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TelegramNotifierTest {

  private HttpServer server;
  private final List<String> methods = new ArrayList<>();
  private final List<JsonNode> bodies = new ArrayList<>();
  private int photoStatus = 200;
  private TelegramNotifier notifier;

  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> {
      String path = exchange.getRequestURI().getPath();
      String method = path.substring(path.lastIndexOf('/') + 1);
      methods.add(method);
      bodies.add(new ObjectMapper().readTree(
          new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
      int status = method.equals("sendPhoto") ? photoStatus : 200;
      byte[] out = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(status, out.length);
      exchange.getResponseBody().write(out);
      exchange.close();
    });
    server.start();
    notifier = new TelegramNotifier(HttpClient.newHttpClient(),
        "http://127.0.0.1:" + server.getAddress().getPort(), "TOKEN", "42");
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private static ReviewItem item(String imageUrl) {
    ScoredOffer offer = new ScoredOffer(withHistory("1", 10, 100, 80, 2000), 80, 80, 0.2, 0, 20, 6.4);
    return new ReviewItem(offer, new Post(imageUrl, "*Item*\n\n🛒 https://s.example/1"));
  }

  @Test
  void sendsTheSummaryThenEachPostAsAPhotoWithCaption() {
    notifier.send(category(), List.of(item("https://img.example/1")));

    assertEquals(List.of("sendMessage", "sendPhoto"), methods);
    JsonNode photo = bodies.get(1);
    assertEquals("42", photo.path("chat_id").asText());
    assertEquals("https://img.example/1", photo.path("photo").asText());
    assertEquals("*Item*\n\n🛒 https://s.example/1", photo.path("caption").asText());
    assertTrue(photo.path("parse_mode").isMissingNode());
  }

  @Test
  void fallsBackToTextWhenThePhotoIsRejected() {
    photoStatus = 400;

    notifier.send(category(), List.of(item("https://img.example/broken")));

    assertEquals(List.of("sendMessage", "sendPhoto", "sendMessage"), methods);
    assertEquals("*Item*\n\n🛒 https://s.example/1", bodies.get(2).path("text").asText());
  }

  @Test
  void sendsTextWhenThereIsNoPicture() {
    notifier.send(category(), List.of(item(null)));
    assertEquals(List.of("sendMessage", "sendMessage"), methods);
  }
}
