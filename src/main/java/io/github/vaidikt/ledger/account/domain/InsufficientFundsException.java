package io.github.vaidikt.ledger.account.domain;

import java.util.UUID;

import io.github.vaidikt.ledger.shared.error.DomainException;
import io.github.vaidikt.ledger.shared.error.ErrorCode;
import io.github.vaidikt.ledger.shared.money.Money;

public class InsufficientFundsException extends DomainException {

    public InsufficientFundsException(UUID accountId, Money available, Money requested) {
        super(ErrorCode.INSUFFICIENT_FUNDS,
                "Account %s has %s available but %s was requested".formatted(accountId, available, requested));
    }
}
