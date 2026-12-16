package dev.dealscout.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DotEnvTest {

  @TempDir
  Path dir;

  @Test
  void readsKeysCommentsQuotesAndExport() throws Exception {
    Path file = dir.resolve(".env");
    Files.writeString(file, """
        # comment
        SHOPEE_APP_ID=123
        export SHOPEE_APP_SECRET="s3cr=et"
        EMPTY=
        STORE='memory'
        not a line
        """);

    Map<String, String> values = DotEnv.read(file);

    assertEquals("123", values.get("SHOPEE_APP_ID"));
    assertEquals("s3cr=et", values.get("SHOPEE_APP_SECRET"));
    assertEquals("memory", values.get("STORE"));
    assertFalse(values.containsKey("EMPTY"));
  }

  @Test
  void environmentWinsOverFile() throws Exception {
    Path file = dir.resolve(".env");
    Files.writeString(file, "STORE=memory\nSHOPEE_APP_ID=from-file\n");

    Map<String, String> merged = DotEnv.merge(file, Map.of("STORE", "firestore"));

    assertEquals("firestore", merged.get("STORE"));
    assertEquals("from-file", merged.get("SHOPEE_APP_ID"));
  }

  @Test
  void missingFileIsFine() {
    assertTrue(DotEnv.merge(dir.resolve("nope.env"), Map.of("A", "1")).containsKey("A"));
  }

  @Test
  void settingsNeverPrintSecrets() {
    Settings settings = Settings.from(Map.of("SHOPEE_APP_ID", "id-123", "SHOPEE_APP_SECRET", "top-secret"));
    assertFalse(settings.toString().contains("top-secret"));
    assertFalse(settings.toString().contains("id-123"));
  }
}
