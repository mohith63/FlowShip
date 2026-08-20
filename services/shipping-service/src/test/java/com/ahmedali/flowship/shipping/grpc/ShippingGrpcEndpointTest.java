package com.ahmedali.flowship.shipping.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.ahmedali.flowship.shipping.domain.Shipment;
import com.ahmedali.flowship.shipping.service.ShipmentService;
import com.ahmedali.flowship.shipping.v1.CreateShipmentRequest;
import com.ahmedali.flowship.shipping.v1.CreateShipmentResponse;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class ShippingGrpcEndpointTest {
  @Test
  void validRequestReturnsShipmentIdentityAndTracking() {
    ShipmentService service = Mockito.mock(ShipmentService.class);
    UUID requestId = UUID.randomUUID();
    UUID orderId = UUID.randomUUID();
    UUID fulfillmentId = UUID.randomUUID();
    Shipment shipment = Shipment.create(requestId, orderId, fulfillmentId);
    shipment.markReadyForPickup();
    when(service.create(requestId, orderId, fulfillmentId)).thenReturn(shipment);
    CapturingObserver observer = new CapturingObserver();

    new ShippingGrpcEndpoint(service, new SimpleMeterRegistry())
        .createShipment(
            CreateShipmentRequest.newBuilder()
                .setRequestId(requestId.toString())
                .setOrderId(orderId.toString())
                .setFulfillmentId(fulfillmentId.toString())
                .build(),
            observer);

    assertThat(observer.response.getShipmentId()).isEqualTo(shipment.getShipmentId().toString());
    assertThat(observer.response.getTrackingNumber()).isEqualTo(shipment.getTrackingNumber());
    assertThat(observer.response.getCarrier()).isEqualTo("FLOWCARRIER");
    assertThat(observer.error).isNull();
  }

  @Test
  void invalidUuidReturnsInvalidArgumentWithoutLeakingAnException() {
    CapturingObserver observer = new CapturingObserver();
    new ShippingGrpcEndpoint(Mockito.mock(ShipmentService.class), new SimpleMeterRegistry())
        .createShipment(
            CreateShipmentRequest.newBuilder()
                .setRequestId("not-a-uuid")
                .setOrderId(UUID.randomUUID().toString())
                .setFulfillmentId(UUID.randomUUID().toString())
                .build(),
            observer);

    assertThat(Status.fromThrowable(observer.error).getCode())
        .isEqualTo(Status.Code.INVALID_ARGUMENT);
    assertThat(Status.fromThrowable(observer.error).getDescription())
        .isEqualTo("request_id must be a UUID");
  }

  private static final class CapturingObserver implements StreamObserver<CreateShipmentResponse> {
    private CreateShipmentResponse response;
    private Throwable error;

    @Override
    public void onNext(CreateShipmentResponse value) {
      response = value;
    }

    @Override
    public void onError(Throwable throwable) {
      error = throwable;
    }

    @Override
    public void onCompleted() {}
  }
}
