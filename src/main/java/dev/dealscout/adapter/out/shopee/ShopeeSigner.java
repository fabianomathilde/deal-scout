package dev.dealscout.adapter.out.shopee;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Builds the Authorization header of the Shopee Affiliate Open API:
 * {@code SHA256 Credential=<appId>, Timestamp=<unix seconds>, Signature=<sha256(appId + timestamp + payload + secret)>}.
 */
public final class ShopeeSigner {

  private final String appId;
  private final String secret;

  public ShopeeSigner(String appId, String secret) {
    this.appId = appId;
    this.secret = secret;
  }

  public String authorization(long timestampSeconds, String payload) {
    String signature = sha256Hex(appId + timestampSeconds + payload + secret);
    return "SHA256 Credential=" + appId + ", Timestamp=" + timestampSeconds + ", Signature=" + signature;
  }

  static String sha256Hex(String value) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 not available", e);
    }
  }
}
