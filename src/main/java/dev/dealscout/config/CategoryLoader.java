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
import java.util.List;

/** Loads category definitions from a JSON file, or from the bundled categories.json. */
public final class CategoryLoader {

  private static final ObjectMapper MAPPER =
      new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

  private CategoryLoader() {}

  public static List<Category> load(String file) {
    try (InputStream in = open(file)) {
      return MAPPER.readValue(in, new TypeReference<List<Category>>() {});
    } catch (IOException e) {
      throw new UncheckedIOException("Could not read categories from " + describe(file), e);
    }
  }

  private static InputStream open(String file) throws IOException {
    if (file != null && !file.isBlank()) {
      return Files.newInputStream(Path.of(file));
    }
    InputStream in = CategoryLoader.class.getResourceAsStream("/categories.json");
    if (in == null) {
      throw new IOException("Bundled categories.json not found");
    }
    return in;
  }

  private static String describe(String file) {
    return file == null || file.isBlank() ? "bundled categories.json" : file;
  }
}
