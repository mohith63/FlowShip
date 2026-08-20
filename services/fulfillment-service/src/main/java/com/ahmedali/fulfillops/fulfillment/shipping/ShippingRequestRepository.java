package com.ahmedali.fulfillops.fulfillment.shipping;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShippingRequestRepository extends JpaRepository<ShippingRequest, UUID> {
  Optional<ShippingRequest> findByFulfillmentId(UUID fulfillmentId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      """
      select r from ShippingRequest r
      where (r.status in :retryable and r.nextAttemptAt <= :now)
         or (r.status = :processing and r.updatedAt <= :stuckBefore)
      order by r.nextAttemptAt
      """)
  List<ShippingRequest> findEligibleForUpdate(
      @Param("retryable") List<ShippingRequestStatus> retryable,
      @Param("processing") ShippingRequestStatus processing,
      @Param("now") Instant now,
      @Param("stuckBefore") Instant stuckBefore,
      Pageable pageable);
}
