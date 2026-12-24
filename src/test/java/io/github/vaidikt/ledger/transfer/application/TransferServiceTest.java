package io.github.vaidikt.ledger.transfer.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.Comparator;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import io.github.vaidikt.ledger.account.domain.Account;
import io.github.vaidikt.ledger.account.domain.AccountNotFoundException;
import io.github.vaidikt.ledger.account.domain.AccountRepository;
import io.github.vaidikt.ledger.account.domain.AccountType;
import io.github.vaidikt.ledger.account.domain.InsufficientFundsException;
import io.github.vaidikt.ledger.idempotency.IdempotencyService;
import io.github.vaidikt.ledger.ledger.application.LedgerPostingService;
import io.github.vaidikt.ledger.ledger.domain.LedgerEntryRepository;
import io.github.vaidikt.ledger.outbox.OutboxWriter;
import io.github.vaidikt.ledger.shared.money.Money;
import io.github.vaidikt.ledger.transfer.application.TransferService.DepositCommand;
import io.github.vaidikt.ledger.transfer.application.TransferService.TransferCommand;
import io.github.vaidikt.ledger.transfer.application.TransferService.TransferResult;
import io.github.vaidikt.ledger.transfer.domain.InvalidTransferException;
import io.github.vaidikt.ledger.transfer.domain.Transfer;
import io.github.vaidikt.ledger.transfer.domain.TransferNotReversibleException;
import io.github.vaidikt.ledger.transfer.domain.TransferRepository;
import io.github.vaidikt.ledger.transfer.domain.TransferStatus;
import io.github.vaidikt.ledger.transfer.domain.TransferType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");
    private static final Currency INR = Currency.getInstance("INR");
    private static final String KEY = "key-123";

    @Mock
    private AccountRepository accounts;
    @Mock
    private TransferRepository transfers;
    @Mock
    private LedgerEntryRepository ledgerEntries;
    @Mock
    private IdempotencyService idempotency;
    @Mock
    private OutboxWriter outbox;

    private TransferService service;
    private Account settlement;
    private Account alice;
    private Account bob;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        // The real posting service, so balances really move; only persistence is mocked.
        LedgerPostingService ledger = new LedgerPostingService(ledgerEntries, clock);
        service = new TransferService(accounts, transfers, ledger, idempotency, outbox, clock);

        settlement = Account.openSystemAccount(UUID.randomUUID(), "Settlement INR", INR, NOW);
        alice = Account.openCustomerAccount(UUID.randomUUID(), "Alice", INR, NOW);
        bob = Account.openCustomerAccount(UUID.randomUUID(), "Bob", INR, NOW);
        alice.credit(inr("500"));
    }

    private static Money inr(String amount) {
        return Money.of(new BigDecimal(amount), "INR");
    }

    /** Makes the locking query return whichever of these accounts were asked for, in id order. */
    private void givenAccounts(Account... existing) {
        when(accounts.findAllByIdForUpdate(anyCollection())).thenAnswer(invocation -> {
            Collection<UUID> ids = invocation.getArgument(0);
            return List.of(existing).stream()
                    .filter(account -> ids.contains(account.getId()))
                    .sorted(Comparator.comparing(Account::getId))
                    .toList();
        });
    }

    @Nested
    class Transfers {

        @Test
        void movesMoneyRemembersTheKeyAndPublishesAnEvent() {
            givenAccounts(alice, bob);

            TransferResult result = service.transfer(KEY,
                    new TransferCommand(alice.getId(), bob.getId(), new BigDecimal("120.50"), "INR", "Dinner"));

            Transfer transfer = result.transfer();
            assertThat(result.replayed()).isFalse();
            assertThat(transfer.type()).isEqualTo(TransferType.TRANSFER);
            assertThat(transfer.status()).isEqualTo(TransferStatus.COMPLETED);
            assertThat(alice.balance()).isEqualTo(inr("379.50"));
            assertThat(bob.balance()).isEqualTo(inr("120.50"));

            verify(transfers).save(transfer);
            verify(idempotency).remember(eq(KEY), anyString(), eq(transfer.getId()));
            verify(outbox).append(eq("Transfer"), eq(transfer.getId()), eq("TransferCompleted"), any(TransferEvent.class));
        }

        @Test
        void retryWithTheSameKeyReturnsTheOriginalWithoutMovingMoney() {
            Transfer original = Transfer.transfer(UUID.randomUUID(), alice.getId(), bob.getId(), inr("50"), null, NOW);
            when(idempotency.findPreviousResult(eq(KEY), anyString())).thenReturn(Optional.of(original.getId()));
            when(transfers.findById(original.getId())).thenReturn(Optional.of(original));

            TransferResult result = service.transfer(KEY,
                    new TransferCommand(alice.getId(), bob.getId(), new BigDecimal("50"), "INR", null));

            assertThat(result.replayed()).isTrue();
            assertThat(result.transfer()).isSameAs(original);
            assertThat(alice.balance()).isEqualTo(inr("500"));
            verifyNoInteractions(accounts, outbox);
            verify(idempotency, never()).remember(anyString(), anyString(), any());
        }

        @Test
        void insufficientFundsIsRejected() {
            givenAccounts(alice, bob);

            assertThatThrownBy(() -> service.transfer(KEY,
                    new TransferCommand(alice.getId(), bob.getId(), new BigDecimal("500.01"), "INR", null)))
                    .isInstanceOf(InsufficientFundsException.class);
            verifyNoInteractions(outbox);
        }

        @Test
        void unknownAccountIsRejected() {
            givenAccounts(alice);
            UUID unknown = UUID.randomUUID();

            assertThatThrownBy(() -> service.transfer(KEY,
                    new TransferCommand(alice.getId(), unknown, BigDecimal.TEN, "INR", null)))
                    .isInstanceOf(AccountNotFoundException.class);
        }

        @Test
        void settlementAccountsCannotBeUsedDirectly() {
            givenAccounts(settlement, alice);

            assertThatThrownBy(() -> service.transfer(KEY,
                    new TransferCommand(alice.getId(), settlement.getId(), BigDecimal.TEN, "INR", null)))
                    .isInstanceOf(InvalidTransferException.class);
        }

        @Test
        void sameSourceAndDestinationIsRejected() {
            assertThatThrownBy(() -> service.transfer(KEY,
                    new TransferCommand(alice.getId(), alice.getId(), BigDecimal.TEN, "INR", null)))
                    .isInstanceOf(InvalidTransferException.class);
            verifyNoInteractions(accounts);
        }

        @Test
        void amountsFinerThanTheCurrencyMinorUnitAreRejected() {
            assertThatThrownBy(() -> service.transfer(KEY,
                    new TransferCommand(alice.getId(), bob.getId(), new BigDecimal("10.005"), "INR", null)))
                    .isInstanceOf(InvalidTransferException.class)
                    .hasMessageContaining("at most 2 decimal places");
            verifyNoInteractions(accounts, idempotency);
        }
    }

    @Nested
    class Deposits {

        @Test
        void settlementAccountPaysTheCustomerAndMayGoNegative() {
            when(accounts.findIdByTypeAndCurrency(AccountType.SYSTEM, "INR")).thenReturn(Optional.of(settlement.getId()));
            givenAccounts(settlement, bob);

            TransferResult result = service.deposit(KEY,
                    new DepositCommand(bob.getId(), new BigDecimal("1000"), "INR", "Salary"));

            assertThat(result.transfer().type()).isEqualTo(TransferType.DEPOSIT);
            assertThat(result.transfer().sourceAccountId()).isEqualTo(settlement.getId());
            assertThat(bob.balance()).isEqualTo(inr("1000"));
            assertThat(settlement.balance()).isEqualTo(inr("-1000"));
            verify(outbox).append(eq("Transfer"), eq(result.transfer().getId()), eq("DepositCompleted"), any());
        }
    }

    @Nested
    class Reversals {

        private Transfer original;

        @BeforeEach
        void aliceAlreadySentBob100() {
            original = Transfer.transfer(UUID.randomUUID(), alice.getId(), bob.getId(), inr("100"), "Rent", NOW);
            alice.debit(inr("100"));
            bob.credit(inr("100"));
        }

        @Test
        void movesTheMoneyBackAndMarksTheOriginal() {
            when(transfers.findByIdForUpdate(original.getId())).thenReturn(Optional.of(original));
            givenAccounts(alice, bob);

            TransferResult result = service.reverse(KEY, original.getId(), "Customer dispute");

            Transfer reversal = result.transfer();
            assertThat(reversal.type()).isEqualTo(TransferType.REVERSAL);
            assertThat(reversal.reversalOf()).isEqualTo(original.getId());
            assertThat(reversal.sourceAccountId()).isEqualTo(bob.getId());
            assertThat(reversal.destinationAccountId()).isEqualTo(alice.getId());
            assertThat(reversal.reference()).isEqualTo("Customer dispute");
            assertThat(original.status()).isEqualTo(TransferStatus.REVERSED);
            assertThat(alice.balance()).isEqualTo(inr("500"));
            assertThat(bob.balance()).isEqualTo(inr("0"));
            verify(outbox).append(eq("Transfer"), eq(reversal.getId()), eq("TransferReversed"), any());
        }

        @Test
        void aTransferCanOnlyBeReversedOnce() {
            original.markReversed();
            when(transfers.findByIdForUpdate(original.getId())).thenReturn(Optional.of(original));

            assertThatThrownBy(() -> service.reverse(KEY, original.getId(), null))
                    .isInstanceOf(TransferNotReversibleException.class);
            verifyNoInteractions(accounts, outbox);
        }
    }
}
