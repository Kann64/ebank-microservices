package com.mourad.analyticsservice.streams;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.streams.KafkaStreams;
import org.apache.kafka.streams.StoreQueryParameters;
import org.apache.kafka.streams.errors.InvalidStateStoreException;
import org.apache.kafka.streams.errors.StreamsUncaughtExceptionHandler.StreamThreadExceptionResponse;
import org.apache.kafka.streams.state.QueryableStoreTypes;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafkaStreams;
import org.springframework.kafka.config.StreamsBuilderFactoryBean;
import org.springframework.kafka.config.StreamsBuilderFactoryBeanConfigurer;
import org.springframework.kafka.config.TopicBuilder;

import java.time.Clock;

@Configuration
@EnableKafkaStreams
public class StreamsConfig {

    /** Same definition as in ebank-service: whichever service starts first creates the topic. */
    @Bean
    NewTopic operationsTopic() {
        return TopicBuilder.name(OperationStatsTopology.TOPIC).partitions(1).replicas(1).build();
    }

    /** By default an error stops the computation until the service is restarted. */
    @Bean
    StreamsBuilderFactoryBeanConfigurer keepRunningAfterErrors() {
        return factory -> factory.setStreamsUncaughtExceptionHandler(
                error -> StreamThreadExceptionResponse.REPLACE_THREAD);
    }

    @Bean
    StatsStore statsStore(StreamsBuilderFactoryBean factory) {
        return () -> {
            KafkaStreams streams = factory.getKafkaStreams();
            if (streams == null) {
                throw new StatsUnavailableException(null);
            }
            try {
                return streams.store(StoreQueryParameters.fromNameAndType(
                        OperationStatsTopology.STATS_STORE, QueryableStoreTypes.windowStore()));
            } catch (InvalidStateStoreException e) {
                throw new StatsUnavailableException(e);
            }
        };
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
