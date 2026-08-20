package com.ahmedali.flowship.shipping.service;

public class ShipmentIdentityConflictException extends RuntimeException {
  public ShipmentIdentityConflictException(String message) {
    super(message);
  }
}
