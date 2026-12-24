package io.github.vaidikt.ledger.ledger.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.List;
import java.util.UUID;

import io.github.vaidikt.ledger.account.domain.Account;
import io.github.vaidikt.ledger.account.domain.InsufficientFundsException;
import io.github.vaidikt.ledger.ledger.application.LedgerPostingService.Posting;
import io.github.vaidikt.ledger.ledger.domain.EntryDirection;
import io.github.vaidikt.ledger.ledger.domain.LedgerEntryRepository;
import io.github.vaidikt.ledger.shared.money.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LedgerPostingServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");
    private static final Currency INR = Currency.getInstance("INR");

    @Mock
    private LedgerEntryRepository entries;

    private LedgerPostingService postingService;
    private Account alice;
    private Account bob;

    @BeforeEach
    void setUp() {
        postingService = new LedgerPostingService(entries, Clock.fixed(NOW, ZoneOffset.UTC));
        alice = Account.openCustomerAccount(UUID.randomUUID(), "Alice", INR, NOW);
        bob = Account.openCustomerAccount(UUID.randomUUID(), "Bob", INR, NOW);
        alice.credit(inr("500"));
    }

    private static Money inr(String amount) {
        return Money.of(new BigDecimal(amount), "INR");
    }

    @Test
    void writesOneDebitAndOneEqualCredit() {
        UUID transferId = UUID.randomUUID();

        Posting posting = postingService.post(transferId, alice, bob, inr("120.75"));

        assertThat(alice.balance()).isEqualTo(inr("379.25"));
        assertThat(bob.balance()).isEqualTo(inr("120.75"));

        assertThat(posting.debit().direction()).isEqualTo(EntryDirection.DEBIT);
        assertThat(posting.debit().accountId()).isEqualTo(alice.getId());
        assertThat(posting.debit().balanceAfter()).isEqualTo(inr("379.25"));

        assertThat(posting.credit().direction()).isEqualTo(EntryDirection.CREDIT);
        assertThat(posting.credit().accountId()).isEqualTo(bob.getId());
        assertThat(posting.credit().balanceAfter()).isEqualTo(inr("120.75"));

        assertThat(List.of(posting.debit(), posting.credit()))
                .allSatisfy(entry -> {
                    assertThat(entry.transferId()).isEqualTo(transferId);
                    assertThat(entry.amount()).isEqualTo(inr("120.75"));
                    assertThat(entry.createdAt()).isEqualTo(NOW);
                });
        verify(entries).saveAll(List.of(posting.debit(), posting.credit()));
    }

    @Test
    void entriesOfAPostingSumToZero() {
        Posting posting = postingService.post(UUID.randomUUID(), alice, bob, inr("42"));

        BigDecimal sum = posting.debit().direction().signed(posting.debit().amount().amount())
                .add(posting.credit().direction().signed(posting.credit().amount().amount()));

        assertThat(sum).isZero();
    }

    @Test
    void insufficientFundsChangesNothing() {
        assertThatThrownBy(() -> postingService.post(UUID.randomUUID(), alice, bob, inr("500.01")))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(alice.balance()).isEqualTo(inr("500"));
        assertThat(bob.balance()).isEqualTo(inr("0"));
        verifyNoInteractions(entries);
    }

    @Test
    void rejectsPostingToTheSameAccount() {
        assertThatThrownBy(() -> postingService.post(UUID.randomUUID(), alice, alice, inr("1")))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(entries);
    }
}
