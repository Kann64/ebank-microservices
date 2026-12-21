package com.mourad.analyticsservice.service;

import com.mourad.analyticsservice.model.OperationStats;
import com.mourad.analyticsservice.service.OperationStatsView.AccountStats;
import com.mourad.analyticsservice.service.OperationStatsView.Step;
import com.mourad.analyticsservice.streams.StatsStore;
import com.mourad.analyticsservice.streams.StatsUnavailableException;
import org.apache.kafka.streams.KeyValue;
import org.apache.kafka.streams.errors.InvalidStateStoreException;
import org.apache.kafka.streams.kstream.Windowed;
import org.apache.kafka.streams.state.KeyValueIterator;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class OperationStatsService {
    private final StatsStore statsStore;
    private final Clock clock;

    public OperationStatsService(StatsStore statsStore, Clock clock) {
        this.statsStore = statsStore;
        this.clock = clock;
    }

    /**
     * @param starts    start of each hour or day to display, the last one going on until now
     * @param accountId null for all accounts
     */
    public OperationStatsView stats(List<Instant> starts, String accountId) {
        TreeMap<Instant, OperationStats> steps = new TreeMap<>();
        starts.forEach(start -> steps.put(start, OperationStats.NONE));
        Map<String, OperationStats> accounts = new HashMap<>();
        OperationStats total = OperationStats.NONE;

        try (KeyValueIterator<Windowed<String>, OperationStats> hours =
                     statsStore.open().fetchAll(steps.firstKey(), clock.instant())) {
            while (hours.hasNext()) {
                KeyValue<Windowed<String>, OperationStats> hour = hours.next();
                String account = hour.key.key();
                accounts.merge(account, hour.value, OperationStats::plus);
                if (accountId == null || accountId.equals(account)) {
                    steps.merge(steps.floorKey(hour.key.window().startTime()), hour.value, OperationStats::plus);
                    total = total.plus(hour.value);
                }
            }
        } catch (InvalidStateStoreException e) {
            // The store can move or close between open() and here
            throw new StatsUnavailableException(e);
        }

        return new OperationStatsView(total,
                steps.entrySet().stream().map(step -> new Step(step.getKey(), step.getValue())).toList(),
                accounts.entrySet().stream()
                        .map(account -> new AccountStats(account.getKey(), account.getValue()))
                        .sorted(Comparator.comparingLong((AccountStats account) -> -account.stats().operations())
                                .thenComparing(AccountStats::accountId))
                        .toList());
    }
}
