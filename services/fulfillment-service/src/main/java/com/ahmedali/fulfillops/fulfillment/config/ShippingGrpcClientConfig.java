package com.ahmedali.fulfillops.fulfillment.config;

import io.grpc.ManagedChannel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.grpc.client.GrpcChannelFactory;

@Configuration
public class ShippingGrpcClientConfig {
  @Bean(destroyMethod = "shutdown")
  ManagedChannel shippingChannel(GrpcChannelFactory channels) {
    return channels.createChannel("shipping");
  }
}
