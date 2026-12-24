package io.github.vaidikt.ledger.account.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import io.github.vaidikt.ledger.account.domain.Account;
import io.github.vaidikt.ledger.account.domain.AccountStatus;
import io.github.vaidikt.ledger.account.domain.AccountType;

public record AccountResponse(
        UUID id,
        String ownerName,
        String currency,
        AccountType type,
        AccountStatus status,
        BigDecimal balance,
        Instant createdAt
) {

    public static AccountResponse from(Account account) {
        return new AccountResponse(
                account.getId(),
                account.ownerName(),
                account.currency().getCurrencyCode(),
                account.type(),
                account.status(),
                account.balance().displayAmount(),
                account.createdAt());
    }
}
