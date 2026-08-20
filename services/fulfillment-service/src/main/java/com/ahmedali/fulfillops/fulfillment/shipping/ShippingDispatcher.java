package com.ahmedali.fulfillops.fulfillment.shipping;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ShippingDispatcher {
  private static final Logger log = LoggerFactory.getLogger(ShippingDispatcher.class);
  private final ShippingRequestTransaction requests;
  private final ShippingCompletionTransaction completion;
  private final ShippingClient client;
  private final MeterRegistry metrics;
  private final ObservationRegistry observations;
  private final int batchSize;
  private final int maxAttempts;
  private final Duration baseBackoff;
  private final Duration maxBackoff;
  private final Duration processingTimeout;

  public ShippingDispatcher(
      ShippingRequestTransaction requests,
      ShippingCompletionTransaction completion,
      ShippingClient client,
      MeterRegistry metrics,
      ObservationRegistry observations,
      @Value("${app.shipping.batch-size:20}") int batchSize,
      @Value("${app.shipping.max-attempts:5}") int maxAttempts,
      @Value("${app.shipping.base-backoff:PT2S}") Duration baseBackoff,
      @Value("${app.shipping.max-backoff:PT1M}") Duration maxBackoff,
      @Value("${app.shipping.processing-timeout:PT1M}") Duration processingTimeout) {
    this.requests = requests;
    this.completion = completion;
    this.client = client;
    this.metrics = metrics;
    this.observations = observations;
    this.batchSize = batchSize;
    this.maxAttempts = maxAttempts;
    this.baseBackoff = baseBackoff;
    this.maxBackoff = maxBackoff;
    this.processingTimeout = processingTimeout;
  }

  @Scheduled(fixedDelayString = "${app.shipping.dispatch-interval:500ms}")
  public void dispatch() {
    Instant now = Instant.now();
    List<ShippingRequest> claimed = requests.claim(batchSize, now, now.minus(processingTimeout));
    claimed.forEach(this::dispatchOne);
  }

  private void dispatchOne(ShippingRequest request) {
    Observation.createNotStarted("fulfillment.shipping.dispatch", observations)
        .lowCardinalityKeyValue("attempt", Integer.toString(request.getAttemptCount()))
        .observe(
            () -> {
              try {
                completion.complete(request.getRequestId(), client.createShipment(request));
              } catch (RuntimeException failure) {
                Duration delay = retryDelay(request.getAttemptCount());
                requests.fail(
                    request.getRequestId(),
                    Instant.now().plus(delay),
                    safeMessage(failure),
                    maxAttempts);
                metrics.counter("shipping.dispatch.retry").increment();
                log.warn(
                    "shipping dispatch failed for request {} on attempt {}",
                    request.getRequestId(),
                    request.getAttemptCount(),
                    failure);
              }
            });
  }

  private Duration retryDelay(int attempt) {
    long multiplier = 1L << Math.min(Math.max(attempt - 1, 0), 20);
    Duration calculated = baseBackoff.multipliedBy(multiplier);
    return calculated.compareTo(maxBackoff) > 0 ? maxBackoff : calculated;
  }

  private static String safeMessage(Throwable failure) {
    String message = failure.getMessage();
    return failure.getClass().getSimpleName() + (message == null ? "" : ": " + message);
  }
}
