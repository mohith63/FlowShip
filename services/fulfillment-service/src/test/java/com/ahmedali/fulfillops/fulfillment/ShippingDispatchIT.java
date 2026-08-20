package com.ahmedali.fulfillops.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ahmedali.fulfillops.fulfillment.config.TestSecurityConfig;
import com.ahmedali.fulfillops.fulfillment.config.TestcontainersConfiguration;
import com.ahmedali.fulfillops.fulfillment.domain.Fulfillment;
import com.ahmedali.fulfillops.fulfillment.domain.FulfillmentRepository;
import com.ahmedali.fulfillops.fulfillment.domain.FulfillmentStatus;
import com.ahmedali.fulfillops.fulfillment.domain.FulfillmentStatusHistory;
import com.ahmedali.fulfillops.fulfillment.domain.FulfillmentStatusHistoryRepository;
import com.ahmedali.fulfillops.fulfillment.messaging.OutboxEventRepository;
import com.ahmedali.fulfillops.fulfillment.service.FulfillmentCommandService;
import com.ahmedali.fulfillops.fulfillment.shipping.ShippingClient;
import com.ahmedali.fulfillops.fulfillment.shipping.ShippingDispatcher;
import com.ahmedali.fulfillops.fulfillment.shipping.ShippingRequest;
import com.ahmedali.fulfillops.fulfillment.shipping.ShippingRequestRepository;
import com.ahmedali.fulfillops.fulfillment.shipping.ShippingRequestStatus;
import com.ahmedali.fulfillops.fulfillment.shipping.ShippingResult;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestSecurityConfig.class})
class ShippingDispatchIT {
  @Autowired private FulfillmentRepository fulfillments;
  @Autowired private FulfillmentStatusHistoryRepository history;
  @Autowired private FulfillmentCommandService commands;
  @Autowired private ShippingRequestRepository requests;
  @Autowired private ShippingDispatcher dispatcher;
  @Autowired private OutboxEventRepository outbox;
  @MockitoBean private ShippingClient client;

  @Test
  void successfulDispatchUsesDurableRequestAndEmitsExistingStatusEvent() {
    Fulfillment fulfillment = packNewFulfillment();
    ShippingRequest durable =
        requests.findByFulfillmentId(fulfillment.getFulfillmentId()).orElseThrow();
    ShippingResult result =
        new ShippingResult(
            UUID.randomUUID(), "FLOWCARRIER", "FS-INTEGRATION-1", "READY_FOR_PICKUP");
    when(client.createShipment(org.mockito.ArgumentMatchers.any())).thenReturn(result);

    dispatcher.dispatch();

    Fulfillment dispatched = fulfillments.findById(fulfillment.getFulfillmentId()).orElseThrow();
    ShippingRequest completed = requests.findById(durable.getRequestId()).orElseThrow();
    assertThat(dispatched.getStatus()).isEqualTo(FulfillmentStatus.DISPATCHED);
    assertThat(dispatched.getTrackingReference()).isEqualTo("FS-INTEGRATION-1");
    assertThat(completed.getStatus()).isEqualTo(ShippingRequestStatus.COMPLETED);
    assertThat(completed.getShipmentId()).isEqualTo(result.shipmentId());
    assertThat(outbox.findAll())
        .anySatisfy(
            event -> assertThat(event.getEventType()).isEqualTo("FulfillmentStatusChanged"));
    verify(client)
        .createShipment(
            org.mockito.ArgumentMatchers.argThat(
                sent -> sent.getRequestId().equals(durable.getRequestId())));
  }

  @Test
  void unavailableShippingKeepsPackedAndPreservesStableRetryIdentity() {
    Fulfillment fulfillment = packNewFulfillment();
    ShippingRequest durable =
        requests.findByFulfillmentId(fulfillment.getFulfillmentId()).orElseThrow();
    when(client.createShipment(org.mockito.ArgumentMatchers.any()))
        .thenThrow(new RuntimeException("shipping unavailable"));

    dispatcher.dispatch();

    Fulfillment stillPacked = fulfillments.findById(fulfillment.getFulfillmentId()).orElseThrow();
    ShippingRequest failed = requests.findById(durable.getRequestId()).orElseThrow();
    assertThat(stillPacked.getStatus()).isEqualTo(FulfillmentStatus.PACKED);
    assertThat(failed.getStatus()).isEqualTo(ShippingRequestStatus.FAILED_RETRYABLE);
    assertThat(failed.getAttemptCount()).isEqualTo(1);
    assertThat(failed.getRequestId()).isEqualTo(durable.getRequestId());
    assertThat(failed.getLastError()).contains("shipping unavailable");
  }

  private Fulfillment packNewFulfillment() {
    Fulfillment fulfillment =
        Fulfillment.create(
            UUID.randomUUID(),
            UUID.randomUUID(),
            "WH-ATL-1",
            Instant.now().plusSeconds(3600),
            UUID.randomUUID());
    fulfillments.save(fulfillment);
    history.save(
        new FulfillmentStatusHistory(
            fulfillment.getFulfillmentId(), FulfillmentStatus.ASSIGNED, "system", null));
    commands.advance(
        fulfillment.getFulfillmentId(),
        0,
        "PICKING",
        null,
        null,
        null,
        "operator-1",
        UUID.randomUUID());
    commands.advance(
        fulfillment.getFulfillmentId(),
        1,
        "PACKED",
        null,
        null,
        null,
        "operator-1",
        UUID.randomUUID());
    return fulfillment;
  }
}
