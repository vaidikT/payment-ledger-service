package io.github.vaidikt.ledger.transfer.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import io.github.vaidikt.ledger.account.domain.Account;
import io.github.vaidikt.ledger.account.domain.AccountNotFoundException;
import io.github.vaidikt.ledger.account.domain.AccountRepository;
import io.github.vaidikt.ledger.account.domain.AccountType;
import io.github.vaidikt.ledger.account.domain.UnsupportedCurrencyException;
import io.github.vaidikt.ledger.idempotency.IdempotencyService;
import io.github.vaidikt.ledger.idempotency.RequestFingerprint;
import io.github.vaidikt.ledger.ledger.application.LedgerPostingService;
import io.github.vaidikt.ledger.outbox.OutboxWriter;
import io.github.vaidikt.ledger.shared.money.Money;
import io.github.vaidikt.ledger.transfer.domain.InvalidTransferException;
import io.github.vaidikt.ledger.transfer.domain.Transfer;
import io.github.vaidikt.ledger.transfer.domain.TransferNotFoundException;
import io.github.vaidikt.ledger.transfer.domain.TransferRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deposits, transfers and reversals.
 * <p>
 * Every operation runs in one database transaction that:
 * <ol>
 *   <li>returns the earlier result if this Idempotency-Key was already used for the same request;</li>
 *   <li>locks the accounts involved, always in id order, so concurrent transfers cannot deadlock;</li>
 *   <li>writes the transfer row and the Idempotency-Key;</li>
 *   <li>posts the double-entry ledger entries and updates the cached balances;</li>
 *   <li>appends an event to the outbox for Kafka.</li>
 * </ol>
 * Either all of it commits or none of it does.
 */
@Service
public class TransferService {

    private final AccountRepository accounts;
    private final TransferRepository transfers;
    private final LedgerPostingService ledger;
    private final IdempotencyService idempotency;
    private final OutboxWriter outbox;
    private final Clock clock;

    public TransferService(AccountRepository accounts, TransferRepository transfers, LedgerPostingService ledger,
                           IdempotencyService idempotency, OutboxWriter outbox, Clock clock) {
        this.accounts = accounts;
        this.transfers = transfers;
        this.ledger = ledger;
        this.idempotency = idempotency;
        this.outbox = outbox;
        this.clock = clock;
    }

    /** Money entering the ledger: the currency's settlement account pays the customer account. */
    @Transactional
    public TransferResult deposit(String idempotencyKey, DepositCommand command) {
        Money amount = toMoney(command.amount(), command.currency());
        String fingerprint = RequestFingerprint.of("DEPOSIT",
                command.accountId(), amount.amount(), amount.currencyCode(), command.reference());
        Optional<TransferResult> previous = previousResult(idempotencyKey, fingerprint);
        if (previous.isPresent()) {
            return previous.get();
        }

        UUID settlementId = accounts.findIdByTypeAndCurrency(AccountType.SYSTEM, amount.currencyCode())
                .orElseThrow(() -> new UnsupportedCurrencyException(amount.currencyCode()));
        Map<UUID, Account> locked = lockAccounts(settlementId, command.accountId());
        Account destination = requireCustomerAccount(locked.get(command.accountId()));

        Transfer transfer = Transfer.deposit(UUID.randomUUID(), settlementId, destination.getId(), amount,
                command.reference(), clock.instant());
        return execute(transfer, locked.get(settlementId), destination, idempotencyKey, fingerprint);
    }

    /** Money moving between two customer accounts. */
    @Transactional
    public TransferResult transfer(String idempotencyKey, TransferCommand command) {
        Money amount = toMoney(command.amount(), command.currency());
        String fingerprint = RequestFingerprint.of("TRANSFER", command.sourceAccountId(),
                command.destinationAccountId(), amount.amount(), amount.currencyCode(), command.reference());
        Optional<TransferResult> previous = previousResult(idempotencyKey, fingerprint);
        if (previous.isPresent()) {
            return previous.get();
        }

        Map<UUID, Account> locked = lockAccounts(command.sourceAccountId(), command.destinationAccountId());
        Account source = requireCustomerAccount(locked.get(command.sourceAccountId()));
        Account destination = requireCustomerAccount(locked.get(command.destinationAccountId()));

        Transfer transfer = Transfer.transfer(UUID.randomUUID(), source.getId(), destination.getId(), amount,
                command.reference(), clock.instant());
        return execute(transfer, source, destination, idempotencyKey, fingerprint);
    }

    /**
     * Moves the money of an earlier deposit or transfer back. The original transfer and its entries
     * are never changed: the reversal is a new transfer, and the original is only marked REVERSED.
     */
    @Transactional
    public TransferResult reverse(String idempotencyKey, UUID originalTransferId, String reason) {
        String fingerprint = RequestFingerprint.of("REVERSAL", originalTransferId, reason);
        Optional<TransferResult> previous = previousResult(idempotencyKey, fingerprint);
        if (previous.isPresent()) {
            return previous.get();
        }

        Transfer original = transfers.findByIdForUpdate(originalTransferId)
                .orElseThrow(() -> new TransferNotFoundException(originalTransferId));
        original.requireReversible();

        Map<UUID, Account> locked = lockAccounts(original.sourceAccountId(), original.destinationAccountId());
        Transfer reversal = Transfer.reversalOf(UUID.randomUUID(), original, reason, clock.instant());
        original.markReversed();

        return execute(reversal, locked.get(reversal.sourceAccountId()), locked.get(reversal.destinationAccountId()),
                idempotencyKey, fingerprint);
    }

    @Transactional(readOnly = true)
    public Transfer get(UUID transferId) {
        return transfers.findById(transferId).orElseThrow(() -> new TransferNotFoundException(transferId));
    }

    private TransferResult execute(Transfer transfer, Account source, Account destination,
                                   String idempotencyKey, String fingerprint) {
        transfers.save(transfer);
        // Flushed immediately: a concurrent duplicate request fails here, before any balance changes.
        idempotency.remember(idempotencyKey, fingerprint, transfer.getId());
        ledger.post(transfer.getId(), source, destination, transfer.amount());
        outbox.append(TransferEvent.AGGREGATE_TYPE, transfer.getId(), TransferEvent.eventType(transfer),
                TransferEvent.from(transfer));
        return new TransferResult(transfer, false);
    }

    private Optional<TransferResult> previousResult(String idempotencyKey, String fingerprint) {
        return idempotency.findPreviousResult(idempotencyKey, fingerprint)
                .map(transferId -> new TransferResult(get(transferId), true));
    }

    /**
     * Locks both accounts with {@code SELECT ... FOR UPDATE} in ascending id order.
     * Two transfers between the same accounts, in opposite directions, therefore always
     * request the locks in the same order and cannot deadlock.
     */
    private Map<UUID, Account> lockAccounts(UUID first, UUID second) {
        if (first.equals(second)) {
            throw new InvalidTransferException("Source and destination must be different accounts");
        }
        List<Account> locked = accounts.findAllByIdForUpdate(Set.of(first, second));
        Map<UUID, Account> byId = locked.stream().collect(Collectors.toMap(Account::getId, Function.identity()));
        for (UUID id : List.of(first, second)) {
            if (!byId.containsKey(id)) {
                throw new AccountNotFoundException(id);
            }
        }
        return byId;
    }

    private static Account requireCustomerAccount(Account account) {
        if (account.type() != AccountType.CUSTOMER) {
            throw new InvalidTransferException("Settlement accounts cannot be used directly; use a deposit instead");
        }
        return account;
    }

    private static Money toMoney(BigDecimal amount, String currencyCode) {
        if (amount == null || amount.signum() <= 0) {
            throw new InvalidTransferException("Amount must be greater than zero");
        }
        Currency currency;
        try {
            currency = Currency.getInstance(currencyCode);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new UnsupportedCurrencyException(String.valueOf(currencyCode));
        }
        int fractionDigits = currency.getDefaultFractionDigits();
        if (amount.stripTrailingZeros().scale() > Math.max(fractionDigits, 0)) {
            throw new InvalidTransferException("%s amounts can have at most %d decimal places, got %s"
                    .formatted(currency.getCurrencyCode(), fractionDigits, amount.toPlainString()));
        }
        return new Money(amount, currency);
    }

    public record DepositCommand(UUID accountId, BigDecimal amount, String currency, String reference) {
    }

    public record TransferCommand(UUID sourceAccountId, UUID destinationAccountId, BigDecimal amount,
                                  String currency, String reference) {
    }

    /** The transfer, and whether it was replayed from an earlier request with the same Idempotency-Key. */
    public record TransferResult(Transfer transfer, boolean replayed) {
    }
}
