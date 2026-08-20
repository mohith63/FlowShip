package com.ahmedali.fulfillops.fulfillment.shipping;

public interface ShippingClient {
  ShippingResult createShipment(ShippingRequest request);
}
