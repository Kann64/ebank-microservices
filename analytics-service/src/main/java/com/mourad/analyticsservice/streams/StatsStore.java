package com.mourad.analyticsservice.streams;

import com.mourad.analyticsservice.model.OperationStats;
import org.apache.kafka.streams.state.ReadOnlyWindowStore;

/** Access to the results of OperationStatsTopology: account -> statistics of each hour. */
public interface StatsStore {
    /** @throws StatsUnavailableException while Kafka Streams is starting or stopped */
    ReadOnlyWindowStore<String, OperationStats> open();
}
