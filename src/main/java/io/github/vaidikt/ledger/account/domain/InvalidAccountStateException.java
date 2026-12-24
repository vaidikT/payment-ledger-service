package io.github.vaidikt.ledger.account.domain;

import java.util.UUID;

import io.github.vaidikt.ledger.shared.error.DomainException;
import io.github.vaidikt.ledger.shared.error.ErrorCode;

public class InvalidAccountStateException extends DomainException {

    public InvalidAccountStateException(UUID accountId, String reason) {
        super(ErrorCode.INVALID_ACCOUNT_STATE, "Account %s: %s".formatted(accountId, reason));
    }
}
