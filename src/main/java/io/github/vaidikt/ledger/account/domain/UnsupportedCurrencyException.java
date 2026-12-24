package io.github.vaidikt.ledger.account.domain;

import io.github.vaidikt.ledger.shared.error.DomainException;
import io.github.vaidikt.ledger.shared.error.ErrorCode;

public class UnsupportedCurrencyException extends DomainException {

    public UnsupportedCurrencyException(String currencyCode) {
        super(ErrorCode.UNSUPPORTED_CURRENCY,
                "Currency %s is not supported: the ledger has no settlement account for it".formatted(currencyCode));
    }
}
