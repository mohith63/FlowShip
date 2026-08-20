package com.ahmedali.flowship.shipping.grpc;

import com.ahmedali.flowship.shipping.domain.Shipment;
import com.ahmedali.flowship.shipping.service.ShipmentIdentityConflictException;
import com.ahmedali.flowship.shipping.service.ShipmentService;
import com.ahmedali.flowship.shipping.v1.CreateShipmentRequest;
import com.ahmedali.flowship.shipping.v1.CreateShipmentResponse;
import com.ahmedali.flowship.shipping.v1.ShipmentStatus;
import com.ahmedali.flowship.shipping.v1.ShippingServiceGrpc;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ShippingGrpcEndpoint extends ShippingServiceGrpc.ShippingServiceImplBase {
  private final ShipmentService shipmentService;
  private final MeterRegistry metrics;

  public ShippingGrpcEndpoint(ShipmentService shipmentService, MeterRegistry metrics) {
    this.shipmentService = shipmentService;
    this.metrics = metrics;
  }

  @Override
  public void createShipment(
      CreateShipmentRequest request, StreamObserver<CreateShipmentResponse> observer) {
    metrics.counter("shipping.grpc.requests").increment();
    try {
      UUID requestId = requiredUuid(request.getRequestId(), "request_id");
      UUID orderId = requiredUuid(request.getOrderId(), "order_id");
      UUID fulfillmentId = requiredUuid(request.getFulfillmentId(), "fulfillment_id");
      Shipment shipment = shipmentService.create(requestId, orderId, fulfillmentId);
      observer.onNext(toResponse(shipment));
      observer.onCompleted();
    } catch (IllegalArgumentException invalid) {
      fail(observer, Status.INVALID_ARGUMENT.withDescription(invalid.getMessage()));
    } catch (ShipmentIdentityConflictException conflict) {
      fail(observer, Status.ALREADY_EXISTS.withDescription(conflict.getMessage()));
    } catch (RuntimeException failure) {
      fail(
          observer,
          Status.UNAVAILABLE.withDescription("shipment creation is temporarily unavailable"));
    }
  }

  private void fail(StreamObserver<CreateShipmentResponse> observer, Status status) {
    metrics.counter("shipping.grpc.failures", "code", status.getCode().name()).increment();
    observer.onError(status.asRuntimeException());
  }

  private static UUID requiredUuid(String raw, String field) {
    if (raw == null || raw.isBlank()) throw new IllegalArgumentException(field + " is required");
    try {
      return UUID.fromString(raw);
    } catch (IllegalArgumentException invalid) {
      throw new IllegalArgumentException(field + " must be a UUID");
    }
  }

  private static CreateShipmentResponse toResponse(Shipment shipment) {
    return CreateShipmentResponse.newBuilder()
        .setShipmentId(shipment.getShipmentId().toString())
        .setFulfillmentId(shipment.getFulfillmentId().toString())
        .setCarrier(shipment.getCarrier())
        .setTrackingNumber(shipment.getTrackingNumber())
        .setShipmentStatus(ShipmentStatus.valueOf(shipment.getStatus().name()))
        .build();
  }
}
