package io.github.vaidikt.ledger.ledger.application;

import java.util.Currency;
import java.util.List;
import java.util.UUID;

import io.github.vaidikt.ledger.account.application.AccountService;
import io.github.vaidikt.ledger.account.domain.Account;
import io.github.vaidikt.ledger.ledger.domain.LedgerEntry;
import io.github.vaidikt.ledger.ledger.domain.LedgerEntryRepository;
import io.github.vaidikt.ledger.shared.money.Money;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read side of the ledger: account statements and consistency checks. */
@Service
@Transactional(readOnly = true)
public class LedgerQueryService {

    private final LedgerEntryRepository entries;
    private final AccountService accountService;

    public LedgerQueryService(LedgerEntryRepository entries, AccountService accountService) {
        this.entries = entries;
        this.accountService = accountService;
    }

    public Page<LedgerEntry> statement(UUID accountId, Pageable pageable) {
        accountService.get(accountId); // 404 for an unknown account instead of an empty page
        return entries.findByAccountId(accountId, pageable);
    }

    /** The debit and credit written for one transfer. */
    public List<LedgerEntry> entriesForTransfer(UUID transferId) {
        return entries.findByTransferId(transferId);
    }

    /** Compares the cached balance on the account with the balance rebuilt from its entries. */
    public AccountReconciliation reconcileAccount(UUID accountId) {
        Account account = accountService.get(accountId);
        Money cached = account.balance();
        Money fromEntries = new Money(entries.sumSignedAmountsByAccount(accountId), account.currency());
        return new AccountReconciliation(accountId, cached, fromEntries, cached.equals(fromEntries));
    }

    /**
     * Checks the core double-entry invariant for one currency: all entries, and all account
     * balances, must add up to exactly zero.
     */
    public CurrencyReconciliation reconcileCurrency(String currencyCode) {
        Currency currency = Currency.getInstance(currencyCode);
        Money entriesTotal = new Money(entries.sumSignedAmountsByCurrency(currency.getCurrencyCode()), currency);
        Money balancesTotal = new Money(entries.sumAccountBalancesByCurrency(currency.getCurrencyCode()), currency);
        boolean balanced = entriesTotal.amount().signum() == 0 && balancesTotal.amount().signum() == 0;
        return new CurrencyReconciliation(currency.getCurrencyCode(), entriesTotal, balancesTotal, balanced);
    }

    public record AccountReconciliation(UUID accountId, Money cachedBalance, Money ledgerBalance, boolean consistent) {
    }

    public record CurrencyReconciliation(String currency, Money entriesTotal, Money balancesTotal, boolean balanced) {
    }
}
