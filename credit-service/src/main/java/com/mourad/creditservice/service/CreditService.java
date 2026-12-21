package com.mourad.creditservice.service;

import com.mourad.creditservice.dto.CreditApplication;
import com.mourad.creditservice.dto.CreditRequestView;
import com.mourad.creditservice.dto.CreditStats;
import com.mourad.creditservice.dto.DecisionCommand;
import com.mourad.creditservice.entity.Channel;
import com.mourad.creditservice.entity.CreditRequest;
import com.mourad.creditservice.entity.CreditStatus;
import com.mourad.creditservice.exception.CreditRequestNotFoundException;
import com.mourad.creditservice.repository.CreditRequestRepository;
import jakarta.validation.Valid;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.UUID;

/**
 * Validation sits here rather than on the controller so that every channel
 * (Angular and the Telegram MCP tool) goes through the same rules.
 */
@Service
@Validated
@Transactional(readOnly = true)
public class CreditService {
    /** Upper bound of an open-ended period; Instant.MAX does not fit in a SQL timestamp. */
    private static final Instant FAR_FUTURE = Instant.parse("9999-01-01T00:00:00Z");

    private final CreditRequestRepository repository;

    public CreditService(CreditRequestRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public CreditRequestView submit(String customerId, String customerName, Channel channel,
                                    @Valid CreditApplication application) {
        return create(null, customerId, customerName, channel, application);
    }

    /** Same as submit, but calling it again with the same confirmation returns the first request. */
    @Transactional
    public CreditRequestView submitOnce(String confirmationId, String customerId, String customerName,
                                        Channel channel, @Valid CreditApplication application) {
        return repository.findByConfirmationIdAndCustomerId(confirmationId, customerId)
                .map(CreditRequestView::of)
                .orElseGet(() -> create(confirmationId, customerId, customerName, channel, application));
    }

    /** Only applies the validation rules: throws a ConstraintViolationException or does nothing. */
    public void check(@Valid CreditApplication application) {
    }

    private CreditRequestView create(String confirmationId, String customerId, String customerName,
                                     Channel channel, CreditApplication application) {
        return CreditRequestView.of(repository.save(CreditRequest.builder()
                .reference(newReference())
                .confirmationId(confirmationId)
                .customerId(customerId)
                .customerName(customerName)
                .channel(channel)
                .amount(application.amount())
                .durationMonths(application.durationMonths())
                .status(CreditStatus.PENDING)
                .createdAt(Instant.now())
                .build()));
    }

    public List<CreditRequestView> findByCustomer(String customerId) {
        return toViews(repository.findByCustomerIdOrderByCreatedAtDesc(customerId));
    }

    /** All requests, or only those with the given status when it is not null. */
    public List<CreditRequestView> findAll(CreditStatus status) {
        return toViews(status == null
                ? repository.findAllByOrderByCreatedAtDesc()
                : repository.findByStatusOrderByCreatedAtDesc(status));
    }

    public CreditRequestView findByReference(String reference) {
        return CreditRequestView.of(get(reference));
    }

    public boolean isOwner(String reference, String customerId) {
        return get(reference).getCustomerId().equals(customerId);
    }

    @Transactional
    public CreditRequestView decide(String reference, String adviserId, @Valid DecisionCommand command) {
        CreditRequest request = get(reference);
        request.decide(command.decision(), command.reason().trim(), adviserId, Instant.now());
        return CreditRequestView.of(request);
    }

    /** Indicators for requests submitted between two days, both included; null means unbounded. */
    public CreditStats stats(LocalDate from, LocalDate to) {
        ZoneId zone = ZoneId.systemDefault();
        Instant start = from == null ? Instant.EPOCH : from.atStartOfDay(zone).toInstant();
        Instant end = to == null ? FAR_FUTURE : to.plusDays(1).atStartOfDay(zone).toInstant();
        List<CreditRequest> requests =
                repository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(start, end);

        OptionalDouble averageMillis = requests.stream()
                .filter(request -> request.getDecidedAt() != null)
                .mapToLong(request -> Duration.between(request.getCreatedAt(), request.getDecidedAt()).toMillis())
                .average();

        return new CreditStats(
                count(requests, CreditStatus.PENDING),
                count(requests, CreditStatus.ACCEPTED),
                count(requests, CreditStatus.REFUSED),
                averageMillis.isPresent() ? averageMillis.getAsDouble() / 1000 : null);
    }

    private CreditRequest get(String reference) {
        return repository.findByReference(reference)
                .orElseThrow(() -> new CreditRequestNotFoundException(reference));
    }

    private static long count(List<CreditRequest> requests, CreditStatus status) {
        return requests.stream().filter(request -> request.getStatus() == status).count();
    }

    private static List<CreditRequestView> toViews(List<CreditRequest> requests) {
        return requests.stream().map(CreditRequestView::of).toList();
    }

    /** For example CR-2026-4F9A1C07. */
    private static String newReference() {
        String random = UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        return "CR-" + Year.now() + "-" + random;
    }
}
