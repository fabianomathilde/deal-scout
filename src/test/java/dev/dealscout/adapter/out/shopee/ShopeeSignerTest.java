package dev.dealscout.adapter.out.shopee;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ShopeeSignerTest {

  @Test
  void hashesWithSha256() {
    assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
        ShopeeSigner.sha256Hex("abc"));
  }

  @Test
  void signsAppIdTimestampPayloadAndSecret() {
    ShopeeSigner signer = new ShopeeSigner("123", "s3cret");
    String payload = "{\"query\":\"{ x }\"}";
    String expected = "SHA256 Credential=123, Timestamp=1700000000, Signature="
        + ShopeeSigner.sha256Hex("1231700000000" + payload + "s3cret");
    assertEquals(expected, signer.authorization(1700000000L, payload));
  }
}
