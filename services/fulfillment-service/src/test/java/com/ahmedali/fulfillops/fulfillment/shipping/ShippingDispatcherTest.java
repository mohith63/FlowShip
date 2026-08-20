package com.ahmedali.fulfillops.fulfillment.shipping;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.ObservationRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class ShippingDispatcherTest {
  @Test
  void successfulCallCompletesUsingTheClaimedStableRequest() {
    ShippingRequest request = ShippingRequest.pending(UUID.randomUUID(), UUID.randomUUID());
    request.markProcessing(Instant.now());
    ShippingRequestTransaction transactions = Mockito.mock(ShippingRequestTransaction.class);
    ShippingCompletionTransaction completion = Mockito.mock(ShippingCompletionTransaction.class);
    ShippingClient client = Mockito.mock(ShippingClient.class);
    ShippingResult result =
        new ShippingResult(UUID.randomUUID(), "FLOWCARRIER", "FS123", "READY_FOR_PICKUP");
    when(transactions.claim(Mockito.anyInt(), Mockito.any(), Mockito.any()))
        .thenReturn(List.of(request));
    when(client.createShipment(same(request))).thenReturn(result);

    dispatcher(transactions, completion, client).dispatch();

    verify(client).createShipment(same(request));
    verify(completion).complete(request.getRequestId(), result);
    verify(transactions, never())
        .fail(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyInt());
  }

  @Test
  void unavailableShippingRecordsRetryAndDoesNotComplete() {
    ShippingRequest request = ShippingRequest.pending(UUID.randomUUID(), UUID.randomUUID());
    request.markProcessing(Instant.now());
    ShippingRequestTransaction transactions = Mockito.mock(ShippingRequestTransaction.class);
    ShippingCompletionTransaction completion = Mockito.mock(ShippingCompletionTransaction.class);
    ShippingClient client = Mockito.mock(ShippingClient.class);
    when(transactions.claim(Mockito.anyInt(), Mockito.any(), Mockito.any()))
        .thenReturn(List.of(request));
    when(client.createShipment(request)).thenThrow(new RuntimeException("unavailable"));

    dispatcher(transactions, completion, client).dispatch();

    verify(transactions)
        .fail(
            Mockito.eq(request.getRequestId()),
            Mockito.any(),
            Mockito.contains("unavailable"),
            Mockito.eq(5));
    verify(completion, never()).complete(Mockito.any(), Mockito.any());
  }

  private static ShippingDispatcher dispatcher(
      ShippingRequestTransaction transactions,
      ShippingCompletionTransaction completion,
      ShippingClient client) {
    return new ShippingDispatcher(
        transactions,
        completion,
        client,
        new SimpleMeterRegistry(),
        ObservationRegistry.create(),
        20,
        5,
        Duration.ofSeconds(2),
        Duration.ofMinutes(1),
        Duration.ofMinutes(1));
  }
}
