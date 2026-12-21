package com.mourad.analyticsservice;

import com.mourad.analyticsservice.model.OperationStats;
import com.mourad.analyticsservice.service.OperationStatsService;
import com.mourad.analyticsservice.service.OperationStatsView;
import com.mourad.analyticsservice.service.OperationStatsView.AccountStats;
import com.mourad.analyticsservice.streams.OperationStatsTopology;
import org.apache.kafka.common.serialization.StringSerializer;
import org.apache.kafka.streams.StreamsBuilder;
import org.apache.kafka.streams.TestInputTopic;
import org.apache.kafka.streams.TopologyTestDriver;
import org.apache.kafka.streams.errors.LogAndContinueExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Properties;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Sends the JSON of ebank-service through the real topology, without a Kafka broker. */
class OperationStatsTests {
    private static final Instant NOW = Instant.parse("2026-12-21T11:30:00Z");
    private static final List<Instant> LAST_24_HOURS = IntStream.rangeClosed(-23, 0)
            .mapToObj(i -> NOW.truncatedTo(ChronoUnit.HOURS).plus(i, ChronoUnit.HOURS)).toList();

    private TopologyTestDriver kafka;
    private TestInputTopic<String, String> operations;
    private OperationStatsService statsService;

    @BeforeEach
    void start() {
        StreamsBuilder builder = new StreamsBuilder();
        new OperationStatsTopology().build(builder);
        Properties properties = new Properties();
        properties.put("deserialization.exception.handler", LogAndContinueExceptionHandler.class);
        kafka = new TopologyTestDriver(builder.build(), properties);
        operations = kafka.createInputTopic(OperationStatsTopology.TOPIC, new StringSerializer(), new StringSerializer());
        statsService = new OperationStatsService(() -> kafka.getWindowStore(OperationStatsTopology.STATS_STORE),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @AfterEach
    void stop() {
        kafka.close();
    }

    @Test
    void addsUpDebitsAndCreditsPerAccount() {
        send("e1", "A", "CREDIT", "100.10", "2026-12-21T11:00:00Z");
        send("e2", "A", "DEBIT", "0.30", "2026-12-21T11:10:00Z");
        send("e3", "B", "DEBIT", "20", "2026-12-21T11:20:00Z");

        OperationStatsView all = statsService.stats(LAST_24_HOURS, null);
        assertStats(all.total(), 3, "20.30", "100.10");
        assertThat(all.accounts()).extracting(AccountStats::accountId).containsExactly("A", "B");
        assertStats(all.accounts().getFirst().stats(), 2, "0.30", "100.10");

        OperationStatsView onlyB = statsService.stats(LAST_24_HOURS, "B");
        assertStats(onlyB.total(), 1, "20", "0");
        assertStats(onlyB.steps().getLast().stats(), 1, "20", "0");
        assertThat(onlyB.accounts()).hasSize(2);
    }

    @Test
    void hoursBecomeSteps() {
        send("e1", "A", "DEBIT", "1", "2026-12-20T11:59:59Z");
        send("e2", "A", "DEBIT", "2", "2026-12-20T12:00:00Z");
        send("e3", "A", "DEBIT", "4", "2026-12-21T10:59:59Z");
        send("e4", "A", "DEBIT", "8", "2026-12-21T11:00:00Z");

        List<OperationStatsView.Step> steps = statsService.stats(LAST_24_HOURS, null).steps();
        assertThat(steps).hasSize(24);
        assertThat(steps.getFirst().start()).isEqualTo("2026-12-20T12:00:00Z");
        assertThat(steps).extracting(step -> step.stats().debits().intValue())
                .startsWith(2, 0).endsWith(0, 4, 8);
    }

    @Test
    void stepsStartWhereTheBrowserSays() {
        // Midnight one hour east of Greenwich
        List<Instant> days = List.of(Instant.parse("2026-12-19T23:00:00Z"), Instant.parse("2026-12-20T23:00:00Z"));
        send("e1", "A", "CREDIT", "1", "2026-12-19T22:59:00Z");
        send("e2", "A", "CREDIT", "2", "2026-12-20T22:59:00Z");
        send("e3", "A", "CREDIT", "4", "2026-12-20T23:00:00Z");

        OperationStatsView stats = statsService.stats(days, null);
        assertThat(stats.steps()).extracting(step -> step.stats().credits().intValue()).containsExactly(2, 4);
        assertStats(stats.total(), 2, "0", "6");
    }

    @Test
    void repeatedEventCountsOnce() {
        send("e1", "A", "DEBIT", "5", "2026-12-21T11:00:00Z");
        send("e2", "A", "DEBIT", "5", "2026-12-21T11:00:00Z");
        send("e1", "A", "DEBIT", "5", "2026-12-21T11:00:00Z");

        assertStats(statsService.stats(LAST_24_HOURS, null).total(), 2, "10", "0");
    }

    @Test
    void delayedEventCountsInTheHourOfItsOperation() {
        send("e1", "B", "DEBIT", "1", "2026-12-21T11:00:00Z");
        send("e2", "A", "DEBIT", "7", "2026-12-21T05:00:00Z");

        List<OperationStatsView.Step> steps = statsService.stats(LAST_24_HOURS, "A").steps();
        assertThat(steps.get(23 - 6).stats().debits()).isEqualByComparingTo("7");
    }

    @Test
    void unreadableMessagesAreSkipped() {
        operations.pipeInput("A", "not json");
        operations.pipeInput("A", "{\"eventId\": \"e0\", \"accountId\": \"A\"}");
        operations.pipeInput("A", (String) null);
        send("e1", "A", "CREDIT", "5", "2026-12-21T11:00:00Z");

        assertStats(statsService.stats(LAST_24_HOURS, null).total(), 1, "0", "5");
    }

    @Test
    void nothingYet() {
        OperationStatsView stats = statsService.stats(LAST_24_HOURS, null);

        assertThat(stats.total()).isEqualTo(OperationStats.NONE);
        assertThat(stats.steps()).hasSize(24);
        assertThat(stats.accounts()).isEmpty();
    }

    private void send(String eventId, String account, String type, String amount, String date) {
        operations.pipeInput(account, """
                {"eventId":"%s","accountId":"%s","type":"%s","amount":%s,"date":"%s"}"""
                .formatted(eventId, account, type, amount, date));
    }

    private static void assertStats(OperationStats stats, long operations, String debits, String credits) {
        assertThat(stats.operations()).isEqualTo(operations);
        assertThat(stats.debits()).isEqualByComparingTo(new BigDecimal(debits));
        assertThat(stats.credits()).isEqualByComparingTo(new BigDecimal(credits));
    }
}
