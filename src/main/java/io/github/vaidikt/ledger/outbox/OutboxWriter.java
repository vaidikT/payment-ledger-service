package io.github.vaidikt.ledger.outbox;

import java.time.Clock;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes events to the outbox table.
 * <p>
 * Publishing straight to Kafka from a business transaction risks two failure modes: the database
 * commits but the message is lost, or the message is sent but the transaction rolls back.
 * Writing the event to a table in the <em>same</em> transaction removes both; {@link OutboxRelay}
 * publishes it afterwards.
 */
@Component
public class OutboxWriter {

    private final OutboxRepository events;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public OutboxWriter(OutboxRepository events, ObjectMapper objectMapper, Clock clock) {
        this.events = events;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void append(String aggregateType, UUID aggregateId, String eventType, Object payload) {
        events.save(OutboxEvent.create(aggregateType, aggregateId, eventType, toJson(payload), clock.instant()));
    }

    private String toJson(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialise outbox payload " + payload.getClass().getName(), ex);
        }
    }
}
