package com.mourad.creditservice.repository;

import com.mourad.creditservice.entity.CreditRequest;
import com.mourad.creditservice.entity.CreditStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CreditRequestRepository extends JpaRepository<CreditRequest, Long> {
    Optional<CreditRequest> findByReference(String reference);

    Optional<CreditRequest> findByConfirmationIdAndCustomerId(String confirmationId, String customerId);

    List<CreditRequest> findByCustomerIdOrderByCreatedAtDesc(String customerId);

    List<CreditRequest> findAllByOrderByCreatedAtDesc();

    List<CreditRequest> findByStatusOrderByCreatedAtDesc(CreditStatus status);

    /** Start included, end excluded. */
    List<CreditRequest> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant start, Instant end);
}
