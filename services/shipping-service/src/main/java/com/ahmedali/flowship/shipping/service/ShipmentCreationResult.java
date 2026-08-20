package com.ahmedali.flowship.shipping.service;

import com.ahmedali.flowship.shipping.domain.Shipment;

record ShipmentCreationResult(Shipment shipment, boolean created) {}
