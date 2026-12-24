package io.github.vaidikt.ledger.account.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;

import io.github.vaidikt.ledger.shared.money.CurrencyMismatchException;
import io.github.vaidikt.ledger.shared.money.Money;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class AccountTest {

    private static final Currency INR = Currency.getInstance("INR");
    private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");

    private static Account newAccount() {
        return Account.openCustomerAccount(UUID.randomUUID(), "Asha Mehta", INR, NOW);
    }

    private static Money inr(String amount) {
        return Money.of(new BigDecimal(amount), "INR");
    }

    @Test
    void newAccountIsActiveWithZeroBalance() {
        Account account = newAccount();

        assertThat(account.type()).isEqualTo(AccountType.CUSTOMER);
        assertThat(account.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(account.balance()).isEqualTo(inr("0"));
        assertThat(account.createdAt()).isEqualTo(NOW);
    }

    @Test
    void ownerNameIsTrimmedAndMustNotBeBlank() {
        assertThat(Account.openCustomerAccount(UUID.randomUUID(), "  Asha  ", INR, NOW).ownerName()).isEqualTo("Asha");
        assertThatThrownBy(() -> Account.openCustomerAccount(UUID.randomUUID(), "   ", INR, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Nested
    class MovingMoney {

        @Test
        void creditAndDebitChangeTheBalance() {
            Account account = newAccount();

            account.credit(inr("1000.50"));
            account.debit(inr("200.25"));

            assertThat(account.balance()).isEqualTo(inr("800.25"));
        }

        @Test
        void customerAccountCannotBeOverdrawn() {
            Account account = newAccount();
            account.credit(inr("100"));

            assertThatThrownBy(() -> account.debit(inr("100.01")))
                    .isInstanceOf(InsufficientFundsException.class);
            assertThat(account.balance()).isEqualTo(inr("100"));
        }

        @Test
        void debitingTheExactBalanceLeavesZero() {
            Account account = newAccount();
            account.credit(inr("100"));

            account.debit(inr("100"));

            assertThat(account.balance()).isEqualTo(inr("0"));
        }

        @Test
        void rejectsAmountsInAnotherCurrency() {
            Account account = newAccount();

            assertThatThrownBy(() -> account.credit(Money.of(BigDecimal.TEN, "USD")))
                    .isInstanceOf(CurrencyMismatchException.class);
        }

        @Test
        void rejectsZeroAndNegativeAmounts() {
            Account account = newAccount();

            assertThatThrownBy(() -> account.credit(inr("0"))).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> account.credit(inr("-5"))).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    class Freezing {

        @Test
        void frozenAccountCannotMoveMoney() {
            Account account = newAccount();
            account.credit(inr("50"));
            account.freeze();

            assertThat(account.status()).isEqualTo(AccountStatus.FROZEN);
            assertThatThrownBy(() -> account.credit(inr("1"))).isInstanceOf(AccountNotActiveException.class);
            assertThatThrownBy(() -> account.debit(inr("1"))).isInstanceOf(AccountNotActiveException.class);
            assertThat(account.balance()).isEqualTo(inr("50"));
        }

        @Test
        void unfreezeRestoresTheAccount() {
            Account account = newAccount();
            account.freeze();

            account.unfreeze();
            account.credit(inr("10"));

            assertThat(account.status()).isEqualTo(AccountStatus.ACTIVE);
            assertThat(account.balance()).isEqualTo(inr("10"));
        }

        @Test
        void invalidStateChangesAreRejected() {
            Account account = newAccount();

            assertThatThrownBy(account::unfreeze).isInstanceOf(InvalidAccountStateException.class);
            account.freeze();
            assertThatThrownBy(account::freeze).isInstanceOf(InvalidAccountStateException.class);
        }
    }
}
