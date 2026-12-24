package io.github.vaidikt.ledger.account.domain;

import java.util.UUID;

import io.github.vaidikt.ledger.shared.error.DomainException;
import io.github.vaidikt.ledger.shared.error.ErrorCode;

public class AccountNotFoundException extends DomainException {

    public AccountNotFoundException(UUID accountId) {
        super(ErrorCode.ACCOUNT_NOT_FOUND, "Account %s does not exist".formatted(accountId));
    }
}
