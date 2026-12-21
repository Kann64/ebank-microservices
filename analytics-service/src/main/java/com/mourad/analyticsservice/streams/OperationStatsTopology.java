package com.mourad.analyticsservice.streams;

import com.mourad.analyticsservice.model.OperationEvent;
import com.mourad.analyticsservice.model.OperationStats;
import org.apache.kafka.common.serialization.Serde;
import org.apache.kafka.common.serialization.Serdes;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.kstream.Consumed;
import org.apache.kafka.streams.kstream.Grouped;
import org.apache.kafka.streams.kstream.Materialized;
import org.apache.kafka.streams.kstream.TimeWindows;
import org.apache.kafka.streams.processor.api.FixedKeyProcessor;
import org.apache.kafka.streams.processor.api.FixedKeyProcessorContext;
import org.apache.kafka.streams.processor.api.FixedKeyRecord;
import org.apache.kafka.streams.state.Stores;
import org.apache.kafka.streams.state.WindowStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.support.serializer.JacksonJsonSerde;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Adds up the operations per account and per hour. Longer periods are sums of hours, made
 * when they are asked for. The stores live in memory: Kafka keeps a copy of them and gives
 * it back when the service restarts.
 */
@Component
public class OperationStatsTopology {
    public static final String TOPIC = "bank-operations";
    public static final String STATS_STORE = "operation-stats-by-hour";
    private static final String SEEN_EVENTS_STORE = "seen-events";

    private static final Duration HOUR = Duration.ofHours(1);
    /** The 30 days that can be displayed, plus the current one. */
    private static final Duration KEPT = Duration.ofDays(31);
    /** How late an operation can arrive, compared to the latest one, and still be counted. */
    private static final Duration ACCEPTED_DELAY = Duration.ofDays(1);

    @Autowired
    public void build(StreamsBuilder builder) {
        Serde<OperationEvent> events = new JacksonJsonSerde<>(OperationEvent.class).ignoreTypeHeaders();
        Serde<OperationStats> stats = new JacksonJsonSerde<>(OperationStats.class).noTypeInfo();

        builder.addStateStore(Stores.windowStoreBuilder(
                Stores.inMemoryWindowStore(SEEN_EVENTS_STORE, ACCEPTED_DELAY.multipliedBy(2), HOUR, false),
                Serdes.String(), Serdes.Boolean()));

        builder.stream(TOPIC, Consumed.with(Serdes.String(), events)
                        // The date of the operation, not of its arrival in Kafka. Negative: ignored
                        .withTimestampExtractor((record, latest) ->
                                record.value() instanceof OperationEvent event && event.isComplete()
                                        ? event.date().toEpochMilli() : -1))
                .processValues(SkipSeenEvents::new, SEEN_EVENTS_STORE)
                .groupByKey(Grouped.with(Serdes.String(), events))
                .windowedBy(TimeWindows.ofSizeAndGrace(HOUR, ACCEPTED_DELAY))
                .aggregate(() -> OperationStats.NONE, (account, event, total) -> total.plus(event),
                        Materialized.<String, OperationStats>as(
                                        Stores.inMemoryWindowStore(STATS_STORE, KEPT, HOUR, false))
                                .withKeySerde(Serdes.String())
                                .withValueSerde(stats)
                                .withCachingDisabled());
    }

    /** ebank-service sends an event again when it is not sure that Kafka received it. */
    private static class SkipSeenEvents implements FixedKeyProcessor<String, OperationEvent, OperationEvent> {
        private FixedKeyProcessorContext<String, OperationEvent> context;
        private WindowStore<String, Boolean> seen;

        @Override
        public void init(FixedKeyProcessorContext<String, OperationEvent> context) {
            this.context = context;
            this.seen = context.getStateStore(SEEN_EVENTS_STORE);
        }

        @Override
        public void process(FixedKeyRecord<String, OperationEvent> record) {
            // A repeated event has the same date, so this finds it exactly
            if (seen.fetch(record.value().eventId(), record.timestamp()) == null) {
                seen.put(record.value().eventId(), true, record.timestamp());
                context.forward(record);
            }
        }
    }
}
