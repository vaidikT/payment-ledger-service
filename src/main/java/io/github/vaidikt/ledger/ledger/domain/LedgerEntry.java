package io.github.vaidikt.ledger.ledger.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import io.github.vaidikt.ledger.account.domain.Account;
import io.github.vaidikt.ledger.shared.money.Money;
import io.github.vaidikt.ledger.shared.persistence.AssignedIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/**
 * One line in the ledger: a single debit or credit on a single account.
 * <p>
 * Entries are append-only. A mistake is never fixed by editing an entry, only by posting
 * a new, opposite transfer (a reversal), so the full history is always preserved.
 */
@Entity
@Immutable
@Table(name = "ledger_entries")
public class LedgerEntry extends AssignedIdEntity {

    @Column(nullable = false, updatable = false)
    private UUID transferId;

    @Column(nullable = false, updatable = false)
    private UUID accountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 6)
    private EntryDirection direction;

    @Column(nullable = false, updatable = false, precision = 19, scale = Money.STORAGE_SCALE)
    private BigDecimal amount;

    @Column(nullable = false, updatable = false, length = 3)
    private String currency;

    /** The account's balance right after this entry, so a statement never needs a running sum. */
    @Column(nullable = false, updatable = false, precision = 19, scale = Money.STORAGE_SCALE)
    private BigDecimal balanceAfter;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected LedgerEntry() {
        // for JPA
    }

    private LedgerEntry(UUID transferId, Account account, EntryDirection direction, Money amount, Instant createdAt) {
        super(UUID.randomUUID());
        this.transferId = Objects.requireNonNull(transferId, "transferId must not be null");
        this.accountId = account.getId();
        this.direction = direction;
        this.amount = amount.amount();
        this.currency = amount.currencyCode();
        this.balanceAfter = account.balance().amount();
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    /** Records a debit. Call it after the account has been debited, so the balance snapshot is current. */
    public static LedgerEntry debit(UUID transferId, Account account, Money amount, Instant createdAt) {
        return new LedgerEntry(transferId, account, EntryDirection.DEBIT, amount, createdAt);
    }

    /** Records a credit. Call it after the account has been credited, so the balance snapshot is current. */
    public static LedgerEntry credit(UUID transferId, Account account, Money amount, Instant createdAt) {
        return new LedgerEntry(transferId, account, EntryDirection.CREDIT, amount, createdAt);
    }

    public UUID transferId() {
        return transferId;
    }

    public UUID accountId() {
        return accountId;
    }

    public EntryDirection direction() {
        return direction;
    }

    public Money amount() {
        return Money.of(amount, currency);
    }

    public Money balanceAfter() {
        return Money.of(balanceAfter, currency);
    }

    public Instant createdAt() {
        return createdAt;
    }
}
