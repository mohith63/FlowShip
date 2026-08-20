package com.ahmedali.fulfillops.fulfillment.shipping;

import com.ahmedali.fulfillops.fulfillment.domain.Fulfillment;
import com.ahmedali.fulfillops.fulfillment.domain.FulfillmentRepository;
import com.ahmedali.fulfillops.fulfillment.domain.FulfillmentStatus;
import com.ahmedali.fulfillops.fulfillment.domain.FulfillmentStatusHistory;
import com.ahmedali.fulfillops.fulfillment.domain.FulfillmentStatusHistoryRepository;
import com.ahmedali.fulfillops.fulfillment.messaging.OutboxEventWriter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ShippingCompletionTransaction {
  private final ShippingRequestRepository requests;
  private final FulfillmentRepository fulfillments;
  private final FulfillmentStatusHistoryRepository history;
  private final OutboxEventWriter outbox;
  private final MeterRegistry metrics;

  public ShippingCompletionTransaction(
      ShippingRequestRepository requests,
      FulfillmentRepository fulfillments,
      FulfillmentStatusHistoryRepository history,
      OutboxEventWriter outbox,
      MeterRegistry metrics) {
    this.requests = requests;
    this.fulfillments = fulfillments;
    this.history = history;
    this.outbox = outbox;
    this.metrics = metrics;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void complete(UUID requestId, ShippingResult result) {
    ShippingRequest request =
        requests
            .findById(requestId)
            .orElseThrow(
                () -> new IllegalStateException("shipping request no longer exists: " + requestId));
    if (request.getStatus() == ShippingRequestStatus.COMPLETED) return;

    Fulfillment fulfillment =
        fulfillments
            .findById(request.getFulfillmentId())
            .orElseThrow(
                () ->
                    new IllegalStateException(
                        "fulfillment no longer exists: " + request.getFulfillmentId()));
    if (fulfillment.getStatus() != FulfillmentStatus.PACKED) {
      request.exhaust("shipment exists but fulfillment is " + fulfillment.getStatus());
      return;
    }

    fulfillment.advanceTo(FulfillmentStatus.DISPATCHED, result.trackingNumber(), null);
    fulfillments.save(fulfillment);
    history.save(
        new FulfillmentStatusHistory(
            fulfillment.getFulfillmentId(),
            FulfillmentStatus.DISPATCHED,
            "shipping-dispatcher",
            "Shipment " + result.shipmentId()));
    request.complete(result);
    outbox.write(
        "FulfillmentStatusChanged",
        1,
        fulfillment.getOrderId(),
        fulfillment.getCorrelationId(),
        null,
        new DispatchedPayload(fulfillment.getFulfillmentId(), "PACKED", "DISPATCHED"));
    metrics.counter("shipping.dispatch.success").increment();
  }

  private record DispatchedPayload(UUID fulfillmentId, String previousStatus, String newStatus) {}
}
