package com.ahmedali.flowship.shipping.domain;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShipmentRepository extends JpaRepository<Shipment, UUID> {
  Optional<Shipment> findByRequestId(UUID requestId);

  Optional<Shipment> findByFulfillmentId(UUID fulfillmentId);
}
