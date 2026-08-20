package com.ahmedali.flowship.shipping.service;

import com.ahmedali.flowship.shipping.domain.Shipment;
import com.ahmedali.flowship.shipping.domain.ShipmentRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ShipmentCreationTransaction {
  private final ShipmentRepository repository;

  public ShipmentCreationTransaction(ShipmentRepository repository) {
    this.repository = repository;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public ShipmentCreationResult createOrFind(UUID requestId, UUID orderId, UUID fulfillmentId) {
    Optional<Shipment> byRequest = repository.findByRequestId(requestId);
    if (byRequest.isPresent()) {
      return new ShipmentCreationResult(
          requireSameIdentity(byRequest.get(), orderId, fulfillmentId), false);
    }
    Optional<Shipment> byFulfillment = repository.findByFulfillmentId(fulfillmentId);
    if (byFulfillment.isPresent()) {
      return new ShipmentCreationResult(
          requireSameIdentity(byFulfillment.get(), orderId, fulfillmentId), false);
    }

    Shipment shipment = Shipment.create(requestId, orderId, fulfillmentId);
    shipment.markReadyForPickup();
    return new ShipmentCreationResult(repository.saveAndFlush(shipment), true);
  }

  private Shipment requireSameIdentity(Shipment shipment, UUID orderId, UUID fulfillmentId) {
    if (!shipment.getOrderId().equals(orderId)
        || !shipment.getFulfillmentId().equals(fulfillmentId)) {
      throw new ShipmentIdentityConflictException(
          "request identity is already associated with another shipment");
    }
    return shipment;
  }
}
