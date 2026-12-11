package dev.dealscout.config;

/**
 * Weights of the five score signals. They should add up to 1.
 *
 * @param discount real discount against the product's own 30-day median price
 * @param velocity sales per day, as a percentile within the category
 * @param earning expected earning per sale (price x commission), as a percentile
 * @param trust rating and official shop
 * @param novelty never sent before, offer with an end time
 */
public record Weights(double discount, double velocity, double earning, double trust, double novelty) {

  public double sum() {
    return discount + velocity + earning + trust + novelty;
  }
}
