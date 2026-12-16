package dev.dealscout.config;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads a local {@code .env} file (KEY=value per line) for development runs. Real environment
 * variables always win, so production settings come from the environment and secrets only.
 */
public final class DotEnv {

  private DotEnv() {}

  /** The process environment, completed with values from {@code file} when it exists. */
  public static Map<String, String> merge(Path file, Map<String, String> environment) {
    Map<String, String> merged = new HashMap<>(read(file));
    environment.forEach((key, value) -> {
      if (value != null && !value.isBlank()) {
        merged.put(key, value);
      } else {
        merged.putIfAbsent(key, value);
      }
    });
    return merged;
  }

  static Map<String, String> read(Path file) {
    Map<String, String> values = new LinkedHashMap<>();
    if (!Files.isRegularFile(file)) {
      return values;
    }
    List<String> lines;
    try {
      lines = Files.readAllLines(file, StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException("Could not read " + file, e);
    }
    for (String raw : lines) {
      String line = raw.strip();
      if (line.startsWith("﻿")) {
        line = line.substring(1);
      }
      if (line.isEmpty() || line.startsWith("#")) {
        continue;
      }
      if (line.startsWith("export ")) {
        line = line.substring("export ".length()).strip();
      }
      int eq = line.indexOf('=');
      if (eq <= 0) {
        continue;
      }
      String key = line.substring(0, eq).strip();
      String value = unquote(line.substring(eq + 1).strip());
      if (!value.isEmpty()) {
        values.put(key, value);
      }
    }
    return values;
  }

  private static String unquote(String value) {
    if (value.length() >= 2) {
      char first = value.charAt(0);
      char last = value.charAt(value.length() - 1);
      if ((first == '"' || first == '\'') && first == last) {
        return value.substring(1, value.length() - 1);
      }
    }
    return value;
  }
}
