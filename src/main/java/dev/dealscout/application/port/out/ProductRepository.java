package dev.dealscout.application.port.out;

import dev.dealscout.domain.Product;
import java.util.Collection;
import java.util.Map;

/** Persists products together with their price and sales history. */
public interface ProductRepository {

  /** Returns the stored products among the given ids, keyed by id. Missing ids are left out. */
  Map<String, Product> findAll(Collection<String> ids);

  void saveAll(Collection<Product> products);
}
