package io.github.vaidikt.ledger.idempotency;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

/** Remembers which transfer a client's Idempotency-Key produced, so a retry gets the same answer. */
@Entity
@Table(name = "idempotency_keys")
public class IdempotencyRecord implements Persistable<String> {

    @Id
    @Column(name = "idempotency_key", length = 80)
    private String key;

    @Column(nullable = false, updatable = false, length = 64)
    private String requestFingerprint;

    @Column(nullable = false, updatable = false)
    private UUID transferId;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Transient
    private boolean isNew = true;

    protected IdempotencyRecord() {
        // for JPA
    }

    public IdempotencyRecord(String key, String requestFingerprint, UUID transferId, Instant createdAt) {
        this.key = key;
        this.requestFingerprint = requestFingerprint;
        this.transferId = transferId;
        this.createdAt = createdAt;
    }

    @Override
    public String getId() {
        return key;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }

    public String requestFingerprint() {
        return requestFingerprint;
    }

    public UUID transferId() {
        return transferId;
    }
}
