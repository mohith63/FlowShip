package com.ahmedali.flowship.shipping.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shipments")
public class Shipment {

  @Id private UUID shipmentId;
  private UUID requestId;
  private UUID orderId;
  private UUID fulfillmentId;
  private String carrier;
  private String trackingNumber;

  @Enumerated(EnumType.STRING)
  private ShipmentStatus status;

  private Instant createdAt;
  private Instant updatedAt;
  @Version private long version;

  protected Shipment() {}

  public static Shipment create(UUID requestId, UUID orderId, UUID fulfillmentId) {
    Shipment shipment = new Shipment();
    shipment.shipmentId = UUID.randomUUID();
    shipment.requestId = requestId;
    shipment.orderId = orderId;
    shipment.fulfillmentId = fulfillmentId;
    shipment.carrier = "FLOWCARRIER";
    shipment.trackingNumber =
        "FS" + shipment.shipmentId.toString().replace("-", "").substring(0, 18).toUpperCase();
    shipment.status = ShipmentStatus.CREATED;
    shipment.createdAt = Instant.now();
    shipment.updatedAt = shipment.createdAt;
    return shipment;
  }

  public void markReadyForPickup() {
    if (status != ShipmentStatus.CREATED) {
      throw new IllegalStateException("only a CREATED shipment can become READY_FOR_PICKUP");
    }
    status = ShipmentStatus.READY_FOR_PICKUP;
    updatedAt = Instant.now();
  }

  public UUID getShipmentId() {
    return shipmentId;
  }

  public UUID getRequestId() {
    return requestId;
  }

  public UUID getOrderId() {
    return orderId;
  }

  public UUID getFulfillmentId() {
    return fulfillmentId;
  }

  public String getCarrier() {
    return carrier;
  }

  public String getTrackingNumber() {
    return trackingNumber;
  }

  public ShipmentStatus getStatus() {
    return status;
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
