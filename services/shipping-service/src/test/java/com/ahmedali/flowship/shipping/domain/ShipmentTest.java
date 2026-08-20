package com.ahmedali.flowship.shipping.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShipmentTest {
  @Test
  void newShipmentMovesFromCreatedToReadyForPickup() {
    Shipment shipment = Shipment.create(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    assertThat(shipment.getStatus()).isEqualTo(ShipmentStatus.CREATED);
    assertThat(shipment.getShipmentId()).isNotNull();
    assertThat(shipment.getCarrier()).isNotBlank();
    assertThat(shipment.getTrackingNumber()).startsWith("FS");

    shipment.markReadyForPickup();
    assertThat(shipment.getStatus()).isEqualTo(ShipmentStatus.READY_FOR_PICKUP);
    assertThatThrownBy(shipment::markReadyForPickup).isInstanceOf(IllegalStateException.class);
  }
}
