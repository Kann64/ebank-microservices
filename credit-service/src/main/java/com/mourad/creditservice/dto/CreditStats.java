package com.mourad.creditservice.dto;

/** averageDecisionSeconds is null when no request of the period has been decided yet. */
public record CreditStats(long pending, long accepted, long refused, Double averageDecisionSeconds) {
}
