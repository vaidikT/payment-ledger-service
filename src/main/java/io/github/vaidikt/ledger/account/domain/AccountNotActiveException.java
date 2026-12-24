package io.github.vaidikt.ledger.account.domain;

import java.util.UUID;

import io.github.vaidikt.ledger.shared.error.DomainException;
import io.github.vaidikt.ledger.shared.error.ErrorCode;

public class AccountNotActiveException extends DomainException {

    public AccountNotActiveException(UUID accountId, AccountStatus status) {
        super(ErrorCode.ACCOUNT_NOT_ACTIVE,
                "Account %s is %s, so money cannot move in or out of it".formatted(accountId, status));
    }
}
