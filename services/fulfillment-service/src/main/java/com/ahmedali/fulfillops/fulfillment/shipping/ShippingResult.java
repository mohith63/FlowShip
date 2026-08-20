package com.ahmedali.fulfillops.fulfillment.shipping;

import java.util.UUID;

public record ShippingResult(
    UUID shipmentId, String carrier, String trackingNumber, String status) {}
