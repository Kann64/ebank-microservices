package com.mourad.ebankservice.dto;

import com.mourad.ebankservice.entity.AccountOperation;
import com.mourad.ebankservice.entity.OperationType;

import java.math.BigDecimal;
import java.time.Instant;

public record OperationView(Long id, OperationType type, BigDecimal amount, String description, Instant date) {
    public static OperationView of(AccountOperation operation) {
        return new OperationView(operation.getId(), operation.getType(), operation.getAmount(),
                operation.getDescription(), operation.getDate());
    }
}
