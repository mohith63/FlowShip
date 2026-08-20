package com.ahmedali.fulfillops.fulfillment.shipping;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shipping_requests")
public class ShippingRequest {
  @Id private UUID requestId;
  private UUID fulfillmentId;
  private UUID orderId;

  @Enumerated(EnumType.STRING)
  private ShippingRequestStatus status;

  private int attemptCount;
  private Instant nextAttemptAt;
  private String lastError;
  private UUID shipmentId;
  private String trackingNumber;
  private String carrier;
  private Instant createdAt;
  private Instant updatedAt;
  @Version private long version;

  protected ShippingRequest() {}

  public static ShippingRequest pending(UUID fulfillmentId, UUID orderId) {
    ShippingRequest request = new ShippingRequest();
    request.requestId = UUID.randomUUID();
    request.fulfillmentId = fulfillmentId;
    request.orderId = orderId;
    request.status = ShippingRequestStatus.PENDING;
    request.nextAttemptAt = Instant.now();
    request.createdAt = request.nextAttemptAt;
    request.updatedAt = request.nextAttemptAt;
    return request;
  }

  public void markProcessing(Instant now) {
    status = ShippingRequestStatus.PROCESSING;
    attemptCount++;
    updatedAt = now;
  }

  public void retryAt(Instant nextAttemptAt, String error, boolean exhausted) {
    status = exhausted ? ShippingRequestStatus.EXHAUSTED : ShippingRequestStatus.FAILED_RETRYABLE;
    this.nextAttemptAt = nextAttemptAt;
    lastError = truncate(error);
    updatedAt = Instant.now();
  }

  public void complete(ShippingResult result) {
    status = ShippingRequestStatus.COMPLETED;
    shipmentId = result.shipmentId();
    trackingNumber = result.trackingNumber();
    carrier = result.carrier();
    lastError = null;
    updatedAt = Instant.now();
  }

  public void exhaust(String error) {
    retryAt(Instant.now(), error, true);
  }

  private static String truncate(String value) {
    if (value == null) return "unknown shipping failure";
    return value.length() <= 1000 ? value : value.substring(0, 1000);
  }

  public UUID getRequestId() {
    return requestId;
  }

  public UUID getFulfillmentId() {
    return fulfillmentId;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public ShippingRequestStatus getStatus() {
    return status;
  }

  public int getAttemptCount() {
    return attemptCount;
  }

  public Instant getNextAttemptAt() {
    return nextAttemptAt;
  }

  public String getLastError() {
    return lastError;
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public String getTrackingNumber() {
    return trackingNumber;
  }

  public String getCarrier() {
    return carrier;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public long getVersion() {
    return version;
  }
}
