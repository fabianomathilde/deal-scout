package dev.dealscout.application.port.out;

import dev.dealscout.domain.Category;
import dev.dealscout.domain.Offer;
import java.util.List;

/** Driven port: a marketplace that lists offers for a category. */
public interface OfferSource {

  /** Marketplace id stored with each product, e.g. "shopee". */
  String source();

  /**
   * Offers for the category's keywords and marketplace categories. A failed query should be
   * skipped so the rest of the run goes on; the returned list may be partial or empty.
   */
  List<Offer> fetch(Category category);
}
