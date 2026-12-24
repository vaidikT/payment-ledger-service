package io.github.vaidikt.ledger.outbox;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import io.github.vaidikt.ledger.shared.persistence.AssignedIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** An event waiting to be published, stored in the same transaction as the change it describes. */
@Entity
@Table(name = "outbox_events")
public class OutboxEvent extends AssignedIdEntity {

    @Column(nullable = false, updatable = false, length = 40)
    private String aggregateType;

    @Column(nullable = false, updatable = false)
    private UUID aggregateId;

    @Column(nullable = false, updatable = false, length = 60)
    private String eventType;

    @Column(nullable = false, updatable = false, columnDefinition = "text")
    private String payload;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private Instant publishedAt;

    protected OutboxEvent() {
        // for JPA
    }

    private OutboxEvent(String aggregateType, UUID aggregateId, String eventType, String payload, Instant createdAt) {
        super(UUID.randomUUID());
        this.aggregateType = Objects.requireNonNull(aggregateType);
        this.aggregateId = Objects.requireNonNull(aggregateId);
        this.eventType = Objects.requireNonNull(eventType);
        this.payload = Objects.requireNonNull(payload);
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public static OutboxEvent create(String aggregateType, UUID aggregateId, String eventType,
                                     String payload, Instant createdAt) {
        return new OutboxEvent(aggregateType, aggregateId, eventType, payload, createdAt);
    }

    public void markPublished(Instant when) {
        this.publishedAt = when;
    }

    public boolean isPublished() {
        return publishedAt != null;
    }

    public String aggregateType() {
        return aggregateType;
    }

    public UUID aggregateId() {
        return aggregateId;
    }

    public String eventType() {
        return eventType;
    }

    public String payload() {
        return payload;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant publishedAt() {
        return publishedAt;
    }
}
