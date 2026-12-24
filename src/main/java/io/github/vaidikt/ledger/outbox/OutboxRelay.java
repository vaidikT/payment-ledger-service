package io.github.vaidikt.ledger.outbox;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Publishes outbox events to Kafka in the order they were written.
 * <p>
 * Delivery is <b>at-least-once</b>: if the service crashes after Kafka accepts a message but before
 * the row is marked published, the message is sent again. Consumers deduplicate on the
 * {@code eventId} header, which never changes for a given event.
 */
@Component
@ConditionalOnProperty(prefix = "ledger.outbox", name = "relay-enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelay {

    static final String EVENT_ID_HEADER = "eventId";
    static final String EVENT_TYPE_HEADER = "eventType";

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepository events;
    private final KafkaTemplate<String, String> kafka;
    private final OutboxProperties properties;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public OutboxRelay(OutboxRepository events, KafkaTemplate<String, String> kafka, OutboxProperties properties,
                       TransactionTemplate transactionTemplate, Clock clock) {
        this.events = events;
        this.kafka = kafka;
        this.properties = properties;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${ledger.outbox.poll-interval-ms:1000}")
    public void relay() {
        Integer published = transactionTemplate.execute(status -> publishBatch());
        if (published != null && published > 0) {
            log.debug("Published {} outbox event(s)", published);
        }
    }

    /**
     * Sends one batch and marks each event published as soon as Kafka confirms it.
     * Stops at the first failure so events stay in order; the rest are retried on the next run.
     *
     * @return the number of events published
     */
    int publishBatch() {
        List<OutboxEvent> batch = events.lockNextBatch(properties.batchSize());
        int published = 0;
        for (OutboxEvent event : batch) {
            try {
                kafka.send(toRecord(event)).get(properties.sendTimeout().toMillis(), TimeUnit.MILLISECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                break;
            } catch (ExecutionException | TimeoutException ex) {
                log.warn("Kafka did not accept outbox event {}, will retry: {}", event.getId(), ex.getMessage());
                break;
            }
            event.markPublished(clock.instant());
            published++;
        }
        return published;
    }

    private ProducerRecord<String, String> toRecord(OutboxEvent event) {
        // Keyed by aggregate id, so all events for one transfer land on the same partition, in order.
        ProducerRecord<String, String> record =
                new ProducerRecord<>(properties.topic(), event.aggregateId().toString(), event.payload());
        record.headers().add(EVENT_ID_HEADER, event.getId().toString().getBytes(StandardCharsets.UTF_8));
        record.headers().add(EVENT_TYPE_HEADER, event.eventType().getBytes(StandardCharsets.UTF_8));
        return record;
    }
}
