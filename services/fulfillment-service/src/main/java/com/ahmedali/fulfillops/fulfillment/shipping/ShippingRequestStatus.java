package com.ahmedali.fulfillops.fulfillment.shipping;

public enum ShippingRequestStatus {
  PENDING,
  PROCESSING,
  FAILED_RETRYABLE,
  COMPLETED,
  EXHAUSTED
}
