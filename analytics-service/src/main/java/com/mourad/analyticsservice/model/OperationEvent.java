package com.mourad.analyticsservice.model;

import java.math.BigDecimal;
import java.time.Instant;

/** An operation recorded by ebank-service. The same eventId can arrive more than once. */
public record OperationEvent(String eventId, String accountId, OperationType type, BigDecimal amount, Instant date) {
    public boolean isComplete() {
        return eventId != null && accountId != null && type != null && amount != null && date != null;
    }
}
