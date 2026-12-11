package dev.dealscout.domain.scoring;

/** Why a product did not make it into the queue. */
public enum Rejection {
  NO_DATA,
  LOW_RATING,
  FEW_SALES,
  LOW_EARNING,
  RECENTLY_SENT,
  NO_REAL_DISCOUNT,
  INFLATED_BEFORE_DISCOUNT,
  FAKE_DISCOUNT
}
