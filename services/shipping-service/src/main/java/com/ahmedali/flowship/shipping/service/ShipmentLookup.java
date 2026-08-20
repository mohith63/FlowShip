package com.ahmedali.flowship.shipping.service;

import com.ahmedali.flowship.shipping.domain.Shipment;
import com.ahmedali.flowship.shipping.domain.ShipmentRepository;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ShipmentLookup {
  private final ShipmentRepository repository;

  public ShipmentLookup(ShipmentRepository repository) {
    this.repository = repository;
  }

  @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
  public Shipment afterUniquenessRace(UUID requestId, UUID orderId, UUID fulfillmentId) {
    Shipment shipment =
        repository
            .findByRequestId(requestId)
            .or(() -> repository.findByFulfillmentId(fulfillmentId))
            .orElseThrow(
                () ->
                    new IllegalStateException(
                        "shipment uniqueness conflict without a surviving row"));
    if (!shipment.getOrderId().equals(orderId)
        || !shipment.getFulfillmentId().equals(fulfillmentId)) {
      throw new ShipmentIdentityConflictException(
          "request identity is already associated with another shipment");
    }
    return shipment;
  }
}
