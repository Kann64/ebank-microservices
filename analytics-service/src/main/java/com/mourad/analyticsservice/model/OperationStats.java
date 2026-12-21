package com.mourad.analyticsservice.model;

import java.math.BigDecimal;

public record OperationStats(long operations, BigDecimal debits, BigDecimal credits) {
    public static final OperationStats NONE = new OperationStats(0, BigDecimal.ZERO, BigDecimal.ZERO);

    public OperationStats plus(OperationEvent event) {
        return plus(event.type() == OperationType.DEBIT
                ? new OperationStats(1, event.amount(), BigDecimal.ZERO)
                : new OperationStats(1, BigDecimal.ZERO, event.amount()));
    }

    public OperationStats plus(OperationStats other) {
        return new OperationStats(operations + other.operations, debits.add(other.debits), credits.add(other.credits));
    }
}
