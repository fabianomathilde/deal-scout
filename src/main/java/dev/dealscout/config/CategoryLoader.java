package dev.dealscout.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import dev.dealscout.domain.Category;
import dev.dealscout.domain.post.PostTemplate;
import java.util.List;

/** Loads category definitions and post wording from JSON files, or from the bundled defaults. */
public final class CategoryLoader {

  private static final ObjectMapper MAPPER =
      new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

  private CategoryLoader() {}

  public static List<Category> load(String file) {
    return read(file, "categories.json", new TypeReference<List<Category>>() {});
  }

  /** Loads the post wording from a JSON file, or from the bundled post-template.json. */
  public static PostTemplate loadPostTemplate(String file) {
    return read(file, "post-template.json", new TypeReference<PostTemplate>() {});
  }

  private static <T> T read(String file, String bundled, TypeReference<T> type) {
    try (InputStream in = open(file, bundled)) {
      return MAPPER.readValue(in, type);
    } catch (IOException e) {
      String source = file == null || file.isBlank() ? "bundled " + bundled : file;
      throw new UncheckedIOException("Could not read " + source, e);
    }
  }

  private static InputStream open(String file, String bundled) throws IOException {
    if (file != null && !file.isBlank()) {
      return Files.newInputStream(Path.of(file));
    }
    InputStream in = CategoryLoader.class.getResourceAsStream("/" + bundled);
    if (in == null) {
      throw new IOException("Bundled " + bundled + " not found");
    }
    return in;
  }
}
