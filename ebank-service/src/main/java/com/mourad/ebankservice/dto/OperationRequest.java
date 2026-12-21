package com.mourad.ebankservice.dto;

import com.mourad.ebankservice.entity.OperationType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record OperationRequest(
        @NotNull(message = "The type is required")
        OperationType type,
        @NotNull(message = "The amount is required")
        @DecimalMin(value = "0.01", message = "The amount must be at least 0.01")
        @DecimalMax(value = "1000000", message = "The amount must be at most 1000000")
        @Digits(integer = 7, fraction = 2, message = "The amount can have at most 2 decimals")
        BigDecimal amount,
        @Size(max = 100, message = "The description can have at most 100 characters")
        String description) {
}
