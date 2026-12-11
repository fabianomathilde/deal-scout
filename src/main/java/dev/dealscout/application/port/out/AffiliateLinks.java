package dev.dealscout.application.port.out;

import java.util.List;
import java.util.Optional;

/** Driven port: turns a product link into an affiliate link of one marketplace. */
public interface AffiliateLinks {

  /** Marketplace id this generator serves. */
  String source();

  /** An affiliate link carrying the tracking tags, or empty when it could not be made. */
  Optional<String> affiliateLink(String productUrl, List<String> trackingTags);
}
