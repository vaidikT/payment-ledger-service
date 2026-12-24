package io.github.vaidikt.ledger.transfer.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import io.github.vaidikt.ledger.shared.money.Money;
import org.junit.jupiter.api.Test;

class TransferTest {

    private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");
    private final UUID alice = UUID.randomUUID();
    private final UUID bob = UUID.randomUUID();

    private static Money inr(String amount) {
        return Money.of(new BigDecimal(amount), "INR");
    }

    @Test
    void reversalSwapsTheAccountsAndKeepsTheAmount() {
        Transfer original = Transfer.transfer(UUID.randomUUID(), alice, bob, inr("75"), "Rent", NOW);

        Transfer reversal = Transfer.reversalOf(UUID.randomUUID(), original, null, NOW);

        assertThat(reversal.type()).isEqualTo(TransferType.REVERSAL);
        assertThat(reversal.sourceAccountId()).isEqualTo(bob);
        assertThat(reversal.destinationAccountId()).isEqualTo(alice);
        assertThat(reversal.amount()).isEqualTo(inr("75"));
        assertThat(reversal.reversalOf()).isEqualTo(original.getId());
        assertThat(reversal.reference()).isEqualTo("Reversal of " + original.getId());
    }

    @Test
    void aReversalCannotBeReversed() {
        Transfer original = Transfer.transfer(UUID.randomUUID(), alice, bob, inr("75"), null, NOW);
        Transfer reversal = Transfer.reversalOf(UUID.randomUUID(), original, "oops", NOW);

        assertThatThrownBy(reversal::markReversed).isInstanceOf(TransferNotReversibleException.class);
    }

    @Test
    void aTransferCanBeMarkedReversedOnlyOnce() {
        Transfer original = Transfer.transfer(UUID.randomUUID(), alice, bob, inr("75"), null, NOW);

        original.markReversed();

        assertThat(original.status()).isEqualTo(TransferStatus.REVERSED);
        assertThatThrownBy(original::markReversed).isInstanceOf(TransferNotReversibleException.class);
    }

    @Test
    void rejectsSameAccountAndNonPositiveAmounts() {
        assertThatThrownBy(() -> Transfer.transfer(UUID.randomUUID(), alice, alice, inr("1"), null, NOW))
                .isInstanceOf(InvalidTransferException.class);
        assertThatThrownBy(() -> Transfer.transfer(UUID.randomUUID(), alice, bob, inr("0"), null, NOW))
                .isInstanceOf(InvalidTransferException.class);
    }
}
