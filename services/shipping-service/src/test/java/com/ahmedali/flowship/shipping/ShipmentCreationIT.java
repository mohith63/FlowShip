package com.ahmedali.flowship.shipping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ahmedali.flowship.shipping.config.TestcontainersConfiguration;
import com.ahmedali.flowship.shipping.domain.Shipment;
import com.ahmedali.flowship.shipping.domain.ShipmentRepository;
import com.ahmedali.flowship.shipping.domain.ShipmentStatus;
import com.ahmedali.flowship.shipping.service.ShipmentIdentityConflictException;
import com.ahmedali.flowship.shipping.service.ShipmentService;
import com.ahmedali.flowship.shipping.v1.CreateShipmentRequest;
import com.ahmedali.flowship.shipping.v1.ShippingServiceGrpc;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.grpc.test.autoconfigure.AutoConfigureTestGrpcTransport;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@AutoConfigureTestGrpcTransport
class ShipmentCreationIT {
  @Autowired private ShipmentService service;
  @Autowired private ShipmentRepository repository;
  @Autowired private GrpcChannelFactory channels;

  @BeforeEach
  void clean() {
    repository.deleteAll();
  }

  @Test
  void duplicateRequestAndFulfillmentReturnOneLogicalShipment() {
    UUID requestId = UUID.randomUUID();
    UUID orderId = UUID.randomUUID();
    UUID fulfillmentId = UUID.randomUUID();

    Shipment first = service.create(requestId, orderId, fulfillmentId);
    Shipment repeatedRequest = service.create(requestId, orderId, fulfillmentId);
    Shipment repeatedFulfillment = service.create(UUID.randomUUID(), orderId, fulfillmentId);

    assertThat(first.getShipmentId()).isEqualTo(repeatedRequest.getShipmentId());
    assertThat(first.getShipmentId()).isEqualTo(repeatedFulfillment.getShipmentId());
    assertThat(first.getStatus()).isEqualTo(ShipmentStatus.READY_FOR_PICKUP);
    assertThat(repository.count()).isEqualTo(1);
  }

  @Test
  void reusingRequestForDifferentFulfillmentIsRejected() {
    UUID requestId = UUID.randomUUID();
    service.create(requestId, UUID.randomUUID(), UUID.randomUUID());
    assertThatThrownBy(() -> service.create(requestId, UUID.randomUUID(), UUID.randomUUID()))
        .isInstanceOf(ShipmentIdentityConflictException.class);
  }

  @Test
  void databaseConstraintRejectsDuplicateFulfillment() {
    UUID fulfillmentId = UUID.randomUUID();
    Shipment first = Shipment.create(UUID.randomUUID(), UUID.randomUUID(), fulfillmentId);
    first.markReadyForPickup();
    repository.saveAndFlush(first);
    Shipment duplicate = Shipment.create(UUID.randomUUID(), UUID.randomUUID(), fulfillmentId);
    duplicate.markReadyForPickup();
    assertThatThrownBy(() -> repository.saveAndFlush(duplicate))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void concurrentDuplicatesProduceOneShipment() throws Exception {
    UUID requestId = UUID.randomUUID();
    UUID orderId = UUID.randomUUID();
    UUID fulfillmentId = UUID.randomUUID();
    CountDownLatch start = new CountDownLatch(1);
    try (var executor = Executors.newFixedThreadPool(8)) {
      List<Future<Shipment>> futures = new ArrayList<>();
      for (int i = 0; i < 8; i++) {
        futures.add(
            executor.submit(
                () -> {
                  start.await();
                  return service.create(requestId, orderId, fulfillmentId);
                }));
      }
      start.countDown();
      List<UUID> ids = new ArrayList<>();
      for (Future<Shipment> future : futures) ids.add(future.get().getShipmentId());
      assertThat(ids).containsOnly(ids.getFirst());
    }
    assertThat(repository.count()).isEqualTo(1);
  }

  @Test
  void generatedStubCallsTheRealGrpcEndpoint() {
    UUID requestId = UUID.randomUUID();
    UUID orderId = UUID.randomUUID();
    UUID fulfillmentId = UUID.randomUUID();
    var response =
        ShippingServiceGrpc.newBlockingStub(channels.createChannel("shipping-test"))
            .createShipment(
                CreateShipmentRequest.newBuilder()
                    .setRequestId(requestId.toString())
                    .setOrderId(orderId.toString())
                    .setFulfillmentId(fulfillmentId.toString())
                    .build());

    assertThat(response.getShipmentId()).isNotBlank();
    assertThat(response.getFulfillmentId()).isEqualTo(fulfillmentId.toString());
    assertThat(response.getTrackingNumber()).startsWith("FS");
    assertThat(repository.count()).isEqualTo(1);
  }
}
