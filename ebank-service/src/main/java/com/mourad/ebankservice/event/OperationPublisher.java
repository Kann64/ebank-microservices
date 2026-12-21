package com.mourad.ebankservice.event;

import com.mourad.ebankservice.entity.AccountOperation;
import com.mourad.ebankservice.repository.AccountOperationRepository;
import org.apache.kafka.clients.admin.NewTopic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sends the recorded operations to Kafka, in order. The table of operations is the waiting
 * list: when Kafka is down, operations still work and are published once it is back.
 */
@Component
public class OperationPublisher {
    public static final String TOPIC = "bank-operations";
    private static final Logger log = LoggerFactory.getLogger(OperationPublisher.class);

    private final AccountOperationRepository operations;
    private final KafkaTemplate<String, OperationEvent> kafka;
    private boolean failing;

    public OperationPublisher(AccountOperationRepository operations, KafkaTemplate<String, OperationEvent> kafka) {
        this.operations = operations;
        this.kafka = kafka;
    }

    @Scheduled(initialDelayString = "${operations.publish-delay}", fixedDelayString = "${operations.publish-delay}")
    public void publishPending() {
        for (AccountOperation operation : operations.findTop100ByPublishedFalseOrderById()) {
            try {
                // The account as key keeps the operations of an account in order
                kafka.send(TOPIC, operation.getAccountId(), OperationEvent.of(operation)).join();
            } catch (RuntimeException e) {
                if (!failing) {
                    log.warn("Could not publish operation {}, trying again until Kafka answers", operation.getId(), e);
                }
                failing = true;
                return;
            }
            operations.markPublished(operation.getId());
            if (failing) {
                log.info("Kafka answers again");
                failing = false;
            }
        }
    }

    @Bean
    static NewTopic operationsTopic() {
        return TopicBuilder.name(TOPIC).partitions(1).replicas(1).build();
    }
}
