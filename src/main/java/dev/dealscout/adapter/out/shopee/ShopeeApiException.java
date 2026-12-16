package dev.dealscout.adapter.out.shopee;

/** An error answered by the Shopee API, with its numeric code when there is one. */
public class ShopeeApiException extends RuntimeException {

  public static final int RATE_LIMITED = 10030;

  private final int code;

  public ShopeeApiException(int code, String message) {
    super("Shopee API error " + code + ": " + message + hint(code));
    this.code = code;
  }

  /** Plain advice for the errors a first run usually hits. Never includes credentials. */
  static String hint(int code) {
    return switch (code) {
      case 10020 -> " (check SHOPEE_APP_ID and SHOPEE_APP_SECRET, and that the computer clock is correct)";
      case 10031, 10035 -> " (this account has no Open API access yet; check the Open API page of the affiliate portal)";
      case 10032, 10033, 10034 -> " (problem with the affiliate account itself; check the affiliate portal)";
      default -> "";
    };
  }

  public int code() {
    return code;
  }

  public boolean rateLimited() {
    return code == RATE_LIMITED;
  }
}
