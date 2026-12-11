package dev.dealscout.adapter.out.shopee;

/** An error answered by the Shopee API, with its numeric code when there is one. */
public class ShopeeApiException extends RuntimeException {

  public static final int RATE_LIMITED = 10030;

  private final int code;

  public ShopeeApiException(int code, String message) {
    super("Shopee API error " + code + ": " + message);
    this.code = code;
  }

  public int code() {
    return code;
  }

  public boolean rateLimited() {
    return code == RATE_LIMITED;
  }
}
