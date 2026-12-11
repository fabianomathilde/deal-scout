package dev.dealscout.adapter.out.memory;

import dev.dealscout.application.port.out.ProductRepository;
import dev.dealscout.domain.Product;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps products in memory; for tests and dry runs. */
public class InMemoryProductRepository implements ProductRepository {

  private final Map<String, Product> products = new ConcurrentHashMap<>();

  @Override
  public Map<String, Product> findAll(Collection<String> ids) {
    Map<String, Product> found = new HashMap<>();
    for (String id : ids) {
      Product product = products.get(id);
      if (product != null) {
        found.put(id, product);
      }
    }
    return found;
  }

  @Override
  public void saveAll(Collection<Product> toSave) {
    for (Product product : toSave) {
      products.put(product.id(), product);
    }
  }

  public int size() {
    return products.size();
  }
}
