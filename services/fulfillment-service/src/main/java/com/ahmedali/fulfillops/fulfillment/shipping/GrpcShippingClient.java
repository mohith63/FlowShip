package com.ahmedali.fulfillops.fulfillment.shipping;

import com.ahmedali.flowship.shipping.v1.CreateShipmentRequest;
import com.ahmedali.flowship.shipping.v1.CreateShipmentResponse;
import com.ahmedali.flowship.shipping.v1.ShippingServiceGrpc;
import io.grpc.ManagedChannel;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class GrpcShippingClient implements ShippingClient {
  private final ShippingServiceGrpc.ShippingServiceBlockingStub stub;
  private final Duration deadline;

  public GrpcShippingClient(
      ManagedChannel shippingChannel,
      @Value("${app.shipping.grpc-deadline:PT3S}") Duration deadline) {
    stub = ShippingServiceGrpc.newBlockingStub(shippingChannel);
    this.deadline = deadline;
  }

  @Override
  public ShippingResult createShipment(ShippingRequest request) {
    CreateShipmentResponse response =
        stub.withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS)
            .createShipment(
                CreateShipmentRequest.newBuilder()
                    .setRequestId(request.getRequestId().toString())
                    .setOrderId(request.getOrderId().toString())
                    .setFulfillmentId(request.getFulfillmentId().toString())
                    .build());
    return new ShippingResult(
        UUID.fromString(response.getShipmentId()),
        response.getCarrier(),
        response.getTrackingNumber(),
        response.getShipmentStatus().name());
  }
}
