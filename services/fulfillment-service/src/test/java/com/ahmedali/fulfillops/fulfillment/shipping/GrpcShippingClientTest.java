package com.ahmedali.fulfillops.fulfillment.shipping;

import static org.assertj.core.api.Assertions.assertThat;

import com.ahmedali.flowship.shipping.v1.CreateShipmentRequest;
import com.ahmedali.flowship.shipping.v1.CreateShipmentResponse;
import com.ahmedali.flowship.shipping.v1.ShipmentStatus;
import com.ahmedali.flowship.shipping.v1.ShippingServiceGrpc;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GrpcShippingClientTest {
  @Test
  void sendsStableRequestIdentityThroughTheGeneratedStub() throws Exception {
    UUID shipmentId = UUID.randomUUID();
    CapturingEndpoint endpoint = new CapturingEndpoint(shipmentId);
    String serverName = InProcessServerBuilder.generateName();
    Server server =
        InProcessServerBuilder.forName(serverName)
            .directExecutor()
            .addService(endpoint)
            .build()
            .start();
    ManagedChannel channel = InProcessChannelBuilder.forName(serverName).directExecutor().build();
    try {
      ShippingRequest request = ShippingRequest.pending(UUID.randomUUID(), UUID.randomUUID());
      ShippingResult result =
          new GrpcShippingClient(channel, Duration.ofSeconds(1)).createShipment(request);

      assertThat(endpoint.request.getRequestId()).isEqualTo(request.getRequestId().toString());
      assertThat(endpoint.request.getOrderId()).isEqualTo(request.getOrderId().toString());
      assertThat(endpoint.request.getFulfillmentId())
          .isEqualTo(request.getFulfillmentId().toString());
      assertThat(result.shipmentId()).isEqualTo(shipmentId);
      assertThat(result.trackingNumber()).isEqualTo("FS-GRPC-1");
    } finally {
      channel.shutdownNow();
      server.shutdownNow();
    }
  }

  private static final class CapturingEndpoint extends ShippingServiceGrpc.ShippingServiceImplBase {
    private final UUID shipmentId;
    private CreateShipmentRequest request;

    private CapturingEndpoint(UUID shipmentId) {
      this.shipmentId = shipmentId;
    }

    @Override
    public void createShipment(
        CreateShipmentRequest request, StreamObserver<CreateShipmentResponse> observer) {
      this.request = request;
      observer.onNext(
          CreateShipmentResponse.newBuilder()
              .setShipmentId(shipmentId.toString())
              .setFulfillmentId(request.getFulfillmentId())
              .setCarrier("FLOWCARRIER")
              .setTrackingNumber("FS-GRPC-1")
              .setShipmentStatus(ShipmentStatus.READY_FOR_PICKUP)
              .build());
      observer.onCompleted();
    }
  }
}
