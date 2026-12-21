package com.mourad.creditservice.dto;

import com.mourad.creditservice.entity.Decision;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DecisionCommand(
        @NotNull(message = "The decision is required")
        Decision decision,

        @NotBlank(message = "The reason is required")
        @Size(max = 500, message = "The reason must be at most 500 characters")
        String reason) {
}
