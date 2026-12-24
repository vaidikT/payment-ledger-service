package io.github.vaidikt.ledger.account.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.Objects;
import java.util.UUID;

import io.github.vaidikt.ledger.shared.money.CurrencyMismatchException;
import io.github.vaidikt.ledger.shared.money.Money;
import io.github.vaidikt.ledger.shared.persistence.AssignedIdEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * An account and its cached balance.
 * <p>
 * The balance is a cache of the account's ledger entries, kept up to date in the same
 * transaction that writes them. All balance changes go through {@link #credit} and
 * {@link #debit}, which enforce the business rules; there are no setters.
 */
@Entity
@Table(name = "accounts")
public class Account extends AssignedIdEntity {

    @Column(nullable = false, length = 120)
    private String ownerName;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private AccountType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private AccountStatus status;

    @Column(nullable = false, precision = 19, scale = Money.STORAGE_SCALE)
    private BigDecimal balance;

    /** Optimistic lock: a second line of defence on top of the row locks taken by transfers. */
    @Version
    private long version;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected Account() {
        // for JPA
    }

    private Account(UUID id, String ownerName, Currency currency, AccountType type, Instant createdAt) {
        super(id);
        this.ownerName = requireOwnerName(ownerName);
        this.currency = currency.getCurrencyCode();
        this.type = type;
        this.status = AccountStatus.ACTIVE;
        this.balance = Money.zero(currency).amount();
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public static Account openCustomerAccount(UUID id, String ownerName, Currency currency, Instant now) {
        return new Account(id, ownerName, currency, AccountType.CUSTOMER, now);
    }

    /** Settlement accounts are normally created by a Flyway migration; this factory exists for tests. */
    public static Account openSystemAccount(UUID id, String ownerName, Currency currency, Instant now) {
        return new Account(id, ownerName, currency, AccountType.SYSTEM, now);
    }

    /** Adds money to the account. */
    public void credit(Money amount) {
        requirePositiveAmountInAccountCurrency(amount);
        requireActive();
        balance = balance().plus(amount).amount();
    }

    /** Takes money out of the account. Customer accounts cannot go below zero. */
    public void debit(Money amount) {
        requirePositiveAmountInAccountCurrency(amount);
        requireActive();
        Money newBalance = balance().minus(amount);
        if (type == AccountType.CUSTOMER && newBalance.isNegative()) {
            throw new InsufficientFundsException(getId(), balance(), amount);
        }
        balance = newBalance.amount();
    }

    public void freeze() {
        requireCustomerAccount("freeze");
        if (status != AccountStatus.ACTIVE) {
            throw new InvalidAccountStateException(getId(), "only an ACTIVE account can be frozen, it is " + status);
        }
        status = AccountStatus.FROZEN;
    }

    public void unfreeze() {
        requireCustomerAccount("unfreeze");
        if (status != AccountStatus.FROZEN) {
            throw new InvalidAccountStateException(getId(), "only a FROZEN account can be unfrozen, it is " + status);
        }
        status = AccountStatus.ACTIVE;
    }

    public Money balance() {
        return new Money(balance, currency());
    }

    public Currency currency() {
        return Currency.getInstance(currency);
    }

    public String ownerName() {
        return ownerName;
    }

    public AccountType type() {
        return type;
    }

    public AccountStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public long version() {
        return version;
    }

    private void requireActive() {
        if (status != AccountStatus.ACTIVE) {
            throw new AccountNotActiveException(getId(), status);
        }
    }

    private void requirePositiveAmountInAccountCurrency(Money amount) {
        Objects.requireNonNull(amount, "amount must not be null");
        if (!amount.currency().equals(currency())) {
            throw new CurrencyMismatchException(currency, amount.currencyCode());
        }
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("Amount must be greater than zero, got " + amount);
        }
    }

    private void requireCustomerAccount(String operation) {
        if (type != AccountType.CUSTOMER) {
            throw new InvalidAccountStateException(getId(), "cannot " + operation + " a " + type + " account");
        }
    }

    private static String requireOwnerName(String ownerName) {
        if (ownerName == null || ownerName.isBlank()) {
            throw new IllegalArgumentException("Owner name must not be blank");
        }
        return ownerName.strip();
    }
}
