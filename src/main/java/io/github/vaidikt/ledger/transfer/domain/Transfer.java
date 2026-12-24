package io.github.vaidikt.ledger.transfer.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import io.github.vaidikt.ledger.shared.money.Money;
import io.github.vaidikt.ledger.shared.persistence.AssignedIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/**
 * A completed money movement from one account to another. Its ledger entries are written
 * in the same transaction. The only change ever made after creation is
 * {@link #markReversed()}.
 */
@Entity
@Table(name = "transfers")
public class Transfer extends AssignedIdEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 10)
    private TransferType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TransferStatus status;

    @Column(nullable = false, updatable = false)
    private UUID sourceAccountId;

    @Column(nullable = false, updatable = false)
    private UUID destinationAccountId;

    @Column(nullable = false, updatable = false, precision = 19, scale = Money.STORAGE_SCALE)
    private BigDecimal amount;

    @Column(nullable = false, updatable = false, length = 3)
    private String currency;

    @Column(updatable = false, length = 140)
    private String reference;

    @Column(updatable = false)
    private UUID reversalOf;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected Transfer() {
        // for JPA
    }

    private Transfer(UUID id, TransferType type, UUID sourceAccountId, UUID destinationAccountId, Money amount,
                     String reference, UUID reversalOf, Instant createdAt) {
        super(Objects.requireNonNull(id, "id must not be null"));
        if (sourceAccountId.equals(destinationAccountId)) {
            throw new InvalidTransferException("Source and destination must be different accounts");
        }
        if (!amount.isPositive()) {
            throw new InvalidTransferException("Amount must be greater than zero");
        }
        this.type = type;
        this.status = TransferStatus.COMPLETED;
        this.sourceAccountId = sourceAccountId;
        this.destinationAccountId = destinationAccountId;
        this.amount = amount.amount();
        this.currency = amount.currencyCode();
        this.reference = reference;
        this.reversalOf = reversalOf;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public static Transfer deposit(UUID id, UUID settlementAccountId, UUID accountId, Money amount,
                                   String reference, Instant now) {
        return new Transfer(id, TransferType.DEPOSIT, settlementAccountId, accountId, amount, reference, null, now);
    }

    public static Transfer transfer(UUID id, UUID sourceAccountId, UUID destinationAccountId, Money amount,
                                    String reference, Instant now) {
        return new Transfer(id, TransferType.TRANSFER, sourceAccountId, destinationAccountId, amount, reference,
                null, now);
    }

    /** A new transfer that moves the original amount back, from the original destination to the original source. */
    public static Transfer reversalOf(UUID id, Transfer original, String reason, Instant now) {
        original.requireReversible();
        String reference = (reason == null || reason.isBlank()) ? "Reversal of " + original.getId() : reason.strip();
        return new Transfer(id, TransferType.REVERSAL, original.destinationAccountId, original.sourceAccountId,
                original.amount(), reference, original.getId(), now);
    }

    public void requireReversible() {
        if (type == TransferType.REVERSAL) {
            throw new TransferNotReversibleException(getId(), "a reversal cannot itself be reversed");
        }
        if (status == TransferStatus.REVERSED) {
            throw new TransferNotReversibleException(getId(), "it has already been reversed");
        }
    }

    public void markReversed() {
        requireReversible();
        status = TransferStatus.REVERSED;
    }

    public TransferType type() {
        return type;
    }

    public TransferStatus status() {
        return status;
    }

    public UUID sourceAccountId() {
        return sourceAccountId;
    }

    public UUID destinationAccountId() {
        return destinationAccountId;
    }

    public Money amount() {
        return Money.of(amount, currency);
    }

    public String reference() {
        return reference;
    }

    public UUID reversalOf() {
        return reversalOf;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
