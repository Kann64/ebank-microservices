package com.mourad.ebankservice.event;

import com.mourad.ebankservice.entity.AccountOperation;
import com.mourad.ebankservice.entity.OperationType;

import java.math.BigDecimal;
import java.time.Instant;

/** What the other services learn about an operation. Sent at least once: eventId identifies repetitions. */
public record OperationEvent(String eventId, String accountId, OperationType type, BigDecimal amount, Instant date) {
    static OperationEvent of(AccountOperation operation) {
        return new OperationEvent(operation.getEventId(), operation.getAccountId(), operation.getType(),
                operation.getAmount(), operation.getDate());
    }
}
