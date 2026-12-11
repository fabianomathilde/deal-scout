package dev.dealscout.adapter.out.firestore;

import dev.dealscout.application.port.out.ProductRepository;
import com.google.api.core.ApiFuture;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.WriteBatch;
import dev.dealscout.domain.Product;
import dev.dealscout.domain.Snapshot;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;

/**
 * Stores one Firestore document per product in the "products" collection, with the snapshots
 * of the last 30 days kept inside it as an array. One read and one write per product per run.
 */
public class FirestoreProductRepository implements ProductRepository, AutoCloseable {

  private static final String COLLECTION = "products";
  private static final int BATCH_LIMIT = 400;

  private final Firestore db;

  public FirestoreProductRepository(Firestore db) {
    this.db = db;
  }

  @Override
  public Map<String, Product> findAll(Collection<String> ids) {
    Map<String, Product> found = new HashMap<>();
    List<String> list = new ArrayList<>(ids);
    for (int i = 0; i < list.size(); i += BATCH_LIMIT) {
      List<String> chunk = list.subList(i, Math.min(list.size(), i + BATCH_LIMIT));
      DocumentReference[] refs = chunk.stream()
          .map(id -> db.collection(COLLECTION).document(id))
          .toArray(DocumentReference[]::new);
      for (DocumentSnapshot doc : await(db.getAll(refs))) {
        if (doc.exists()) {
          Product product = fromDocument(doc);
          found.put(product.id(), product);
        }
      }
    }
    return found;
  }

  @Override
  public void saveAll(Collection<Product> products) {
    List<Product> list = new ArrayList<>(products);
    for (int i = 0; i < list.size(); i += BATCH_LIMIT) {
      WriteBatch batch = db.batch();
      for (Product product : list.subList(i, Math.min(list.size(), i + BATCH_LIMIT))) {
        batch.set(db.collection(COLLECTION).document(product.id()), toDocument(product));
      }
      await(batch.commit());
    }
  }

  static Map<String, Object> toDocument(Product p) {
    Map<String, Object> doc = new LinkedHashMap<>();
    doc.put("source", p.source());
    doc.put("sourceItemId", p.sourceItemId());
    doc.put("name", p.name());
    doc.put("category", p.category());
    doc.put("productUrl", p.productUrl());
    doc.put("affiliateUrl", p.affiliateUrl());
    doc.put("imageUrl", p.imageUrl());
    doc.put("shopName", p.shopName());
    doc.put("officialShop", p.officialShop());
    doc.put("offerEndsAt", millis(p.offerEndsAt()));
    doc.put("lastNotifiedAt", millis(p.lastNotifiedAt()));
    List<Map<String, Object>> snapshots = new ArrayList<>();
    for (Snapshot s : p.snapshots()) {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("at", s.at().toEpochMilli());
      m.put("price", s.price());
      m.put("totalSales", s.totalSales());
      m.put("rating", s.rating());
      m.put("commissionRate", s.commissionRate());
      m.put("reportedDiscountRate", s.reportedDiscountRate());
      snapshots.add(m);
    }
    doc.put("snapshots", snapshots);
    return doc;
  }

  @SuppressWarnings("unchecked")
  static Product fromDocument(DocumentSnapshot doc) {
    Product p = new Product(doc.getString("source"), doc.getString("sourceItemId"));
    p.name(doc.getString("name"));
    p.category(doc.getString("category"));
    p.productUrl(doc.getString("productUrl"));
    p.affiliateUrl(doc.getString("affiliateUrl"));
    p.imageUrl(doc.getString("imageUrl"));
    p.shopName(doc.getString("shopName"));
    p.officialShop(Boolean.TRUE.equals(doc.getBoolean("officialShop")));
    p.offerEndsAt(instant(doc.getLong("offerEndsAt")));
    p.lastNotifiedAt(instant(doc.getLong("lastNotifiedAt")));
    Object raw = doc.get("snapshots");
    if (raw instanceof List<?> list) {
      for (Object item : list) {
        Map<String, Object> m = (Map<String, Object>) item;
        p.record(new Snapshot(
            Instant.ofEpochMilli(((Number) m.get("at")).longValue()),
            ((Number) m.get("price")).doubleValue(),
            ((Number) m.get("totalSales")).longValue(),
            ((Number) m.get("rating")).doubleValue(),
            ((Number) m.get("commissionRate")).doubleValue(),
            ((Number) m.get("reportedDiscountRate")).doubleValue()));
      }
    }
    return p;
  }

  private static Long millis(Instant instant) {
    return instant == null ? null : instant.toEpochMilli();
  }

  private static Instant instant(Long millis) {
    return millis == null ? null : Instant.ofEpochMilli(millis);
  }

  private static <T> T await(ApiFuture<T> future) {
    try {
      return future.get();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while talking to Firestore", e);
    } catch (ExecutionException e) {
      throw new IllegalStateException("Firestore call failed", e.getCause());
    }
  }

  @Override
  public void close() throws Exception {
    db.close();
  }
}
