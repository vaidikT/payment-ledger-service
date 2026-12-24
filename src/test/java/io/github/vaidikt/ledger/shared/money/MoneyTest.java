package io.github.vaidikt.ledger.shared.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void equalAmountsWithDifferentScalesAreEqual() {
        assertThat(Money.of(new BigDecimal("10"), "INR")).isEqualTo(Money.of(new BigDecimal("10.0000"), "INR"));
    }

    @Test
    void addsAndSubtractsInTheSameCurrency() {
        Money a = Money.of(new BigDecimal("10.10"), "INR");
        Money b = Money.of(new BigDecimal("0.20"), "INR");

        assertThat(a.plus(b)).isEqualTo(Money.of(new BigDecimal("10.30"), "INR"));
        assertThat(b.minus(a).isNegative()).isTrue();
    }

    @Test
    void refusesToMixCurrencies() {
        assertThatThrownBy(() -> Money.of(BigDecimal.ONE, "INR").plus(Money.of(BigDecimal.ONE, "USD")))
                .isInstanceOf(CurrencyMismatchException.class);
    }

    @Test
    void displaysUsingTheCurrencyMinorUnit() {
        assertThat(Money.of(new BigDecimal("12.345"), "INR").displayAmount()).isEqualByComparingTo("12.34");
        assertThat(Money.of(new BigDecimal("1500.6"), "JPY").displayAmount()).isEqualByComparingTo("1501");
        assertThat(Money.of(new BigDecimal("12.5"), "INR")).hasToString("12.50 INR");
    }
}
