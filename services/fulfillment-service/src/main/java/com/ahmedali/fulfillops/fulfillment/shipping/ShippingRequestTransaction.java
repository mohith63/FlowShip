package com.ahmedali.fulfillops.fulfillment.shipping;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ShippingRequestTransaction {
  private final ShippingRequestRepository repository;

  public ShippingRequestTransaction(ShippingRequestRepository repository) {
    this.repository = repository;
  }

  public ShippingRequest ensurePending(UUID fulfillmentId, UUID orderId) {
    return repository
        .findByFulfillmentId(fulfillmentId)
        .orElseGet(() -> repository.save(ShippingRequest.pending(fulfillmentId, orderId)));
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public List<ShippingRequest> claim(int batchSize, Instant now, Instant stuckBefore) {
    List<ShippingRequest> requests =
        repository.findEligibleForUpdate(
            List.of(ShippingRequestStatus.PENDING, ShippingRequestStatus.FAILED_RETRYABLE),
            ShippingRequestStatus.PROCESSING,
            now,
            stuckBefore,
            PageRequest.of(0, batchSize));
    requests.forEach(request -> request.markProcessing(now));
    return repository.saveAll(requests);
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void fail(UUID requestId, Instant nextAttemptAt, String error, int maxAttempts) {
    repository
        .findById(requestId)
        .ifPresent(
            request ->
                request.retryAt(nextAttemptAt, error, request.getAttemptCount() >= maxAttempts));
  }
}
