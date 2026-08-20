package com.ahmedali.flowship.shipping.service;

import com.ahmedali.flowship.shipping.domain.Shipment;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class ShipmentService {
  private final ShipmentCreationTransaction creation;
  private final ShipmentLookup lookup;
  private final MeterRegistry metrics;

  public ShipmentService(
      ShipmentCreationTransaction creation, ShipmentLookup lookup, MeterRegistry metrics) {
    this.creation = creation;
    this.lookup = lookup;
    this.metrics = metrics;
  }

  public Shipment create(UUID requestId, UUID orderId, UUID fulfillmentId) {
    try {
      ShipmentCreationResult result = creation.createOrFind(requestId, orderId, fulfillmentId);
      metrics
          .counter(result.created() ? "shipping.creation.success" : "shipping.duplicate.request")
          .increment();
      return result.shipment();
    } catch (DataIntegrityViolationException race) {
      metrics.counter("shipping.duplicate.request").increment();
      return lookup.afterUniquenessRace(requestId, orderId, fulfillmentId);
    } catch (RuntimeException failure) {
      metrics.counter("shipping.creation.failed").increment();
      throw failure;
    }
  }
}
