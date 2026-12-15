package io.github.vaidikt.ledger.shared.money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/**
 * Immutable monetary amount in a single currency.
 * <p>
 * Amounts are always kept at {@link #STORAGE_SCALE} decimal places so that two equal amounts
 * are also {@code equals()}, and arithmetic between different currencies is rejected.
 */
public record Money(BigDecimal amount, Currency currency) {

    public static final int STORAGE_SCALE = 4;

    public Money {
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(currency, "currency must not be null");
        amount = amount.setScale(STORAGE_SCALE, RoundingMode.HALF_EVEN);
    }

    public static Money of(BigDecimal amount, String currencyCode) {
        return new Money(amount, Currency.getInstance(currencyCode));
    }

    public static Money zero(Currency currency) {
        return new Money(BigDecimal.ZERO, currency);
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(amount.add(other.amount), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(amount.subtract(other.amount), currency);
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    public boolean isNegative() {
        return amount.signum() < 0;
    }

    public String currencyCode() {
        return currency.getCurrencyCode();
    }

    /** Amount rounded to the currency's minor unit, e.g. 2 decimals for INR, 0 for JPY. */
    public BigDecimal displayAmount() {
        return amount.setScale(currency.getDefaultFractionDigits(), RoundingMode.HALF_EVEN);
    }

    private void requireSameCurrency(Money other) {
        if (!currency.equals(other.currency)) {
            throw new CurrencyMismatchException(currencyCode(), other.currencyCode());
        }
    }

    @Override
    public String toString() {
        return displayAmount().toPlainString() + " " + currencyCode();
    }
}
