package io.github.vaidikt.ledger.account.application;

import java.time.Clock;
import java.util.Currency;
import java.util.UUID;

import io.github.vaidikt.ledger.account.domain.Account;
import io.github.vaidikt.ledger.account.domain.AccountNotFoundException;
import io.github.vaidikt.ledger.account.domain.AccountRepository;
import io.github.vaidikt.ledger.account.domain.AccountType;
import io.github.vaidikt.ledger.account.domain.UnsupportedCurrencyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Use cases for opening, reading and freezing accounts. Moving money lives in the transfer module. */
@Service
public class AccountService {

    private final AccountRepository accounts;
    private final Clock clock;

    public AccountService(AccountRepository accounts, Clock clock) {
        this.accounts = accounts;
        this.clock = clock;
    }

    @Transactional
    public Account open(String ownerName, String currencyCode) {
        Currency currency = parseCurrency(currencyCode);
        // A currency is supported exactly when the ledger has a settlement account for it,
        // so adding a currency is a data change, not a code change.
        if (!accounts.existsByTypeAndCurrency(AccountType.SYSTEM, currency.getCurrencyCode())) {
            throw new UnsupportedCurrencyException(currency.getCurrencyCode());
        }
        Account account = Account.openCustomerAccount(UUID.randomUUID(), ownerName, currency, clock.instant());
        return accounts.save(account);
    }

    @Transactional(readOnly = true)
    public Account get(UUID accountId) {
        return accounts.findById(accountId).orElseThrow(() -> new AccountNotFoundException(accountId));
    }

    @Transactional(readOnly = true)
    public Page<Account> list(Pageable pageable) {
        return accounts.findAll(pageable);
    }

    @Transactional
    public Account freeze(UUID accountId) {
        Account account = get(accountId);
        account.freeze();
        return account;
    }

    @Transactional
    public Account unfreeze(UUID accountId) {
        Account account = get(accountId);
        account.unfreeze();
        return account;
    }

    private static Currency parseCurrency(String currencyCode) {
        try {
            return Currency.getInstance(currencyCode);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new UnsupportedCurrencyException(String.valueOf(currencyCode));
        }
    }
}
