package com.mourad.creditservice.dto;

import com.mourad.creditservice.entity.Channel;
import com.mourad.creditservice.entity.CreditRequest;
import com.mourad.creditservice.entity.CreditStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record CreditRequestView(
        String reference,
        String customerName,
        BigDecimal amount,
        int durationMonths,
        Channel channel,
        CreditStatus status,
        Instant createdAt,
        Instant decidedAt,
        String decisionReason) {

    public static CreditRequestView of(CreditRequest request) {
        return new CreditRequestView(
                request.getReference(),
                request.getCustomerName(),
                request.getAmount(),
                request.getDurationMonths(),
                request.getChannel(),
                request.getStatus(),
                request.getCreatedAt(),
                request.getDecidedAt(),
                request.getDecisionReason());
    }
}
