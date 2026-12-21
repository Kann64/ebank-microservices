package com.mourad.creditservice.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/** What the client chooses. Identity and channel are added by the server. */
public record CreditApplication(
        @NotNull(message = "The amount is required")
        @DecimalMin(value = "1000", message = "The amount must be at least 1000")
        @DecimalMax(value = "1000000", message = "The amount must be at most 1000000")
        @Digits(integer = 10, fraction = 2, message = "The amount can have at most 2 decimals")
        BigDecimal amount,

        @NotNull(message = "The duration is required")
        @Min(value = 6, message = "The duration must be at least 6 months")
        @Max(value = 360, message = "The duration must be at most 360 months")
        Integer durationMonths) {
}
