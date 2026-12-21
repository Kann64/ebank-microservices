package com.mourad.analyticsservice.service;

import com.mourad.analyticsservice.model.OperationStats;

import java.time.Instant;
import java.util.List;

/**
 * total and steps are about the selected account, or all of them; accounts always lists
 * every account with operations since the first step, the most active first.
 */
public record OperationStatsView(OperationStats total, List<Step> steps, List<AccountStats> accounts) {
    /** One of the requested hours or days, also when nothing happened. */
    public record Step(Instant start, OperationStats stats) {
    }

    public record AccountStats(String accountId, OperationStats stats) {
    }
}
