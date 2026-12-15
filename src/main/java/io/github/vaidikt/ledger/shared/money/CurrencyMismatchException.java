package io.github.vaidikt.ledger.shared.money;

import io.github.vaidikt.ledger.shared.error.DomainException;
import io.github.vaidikt.ledger.shared.error.ErrorCode;

public class CurrencyMismatchException extends DomainException {

    public CurrencyMismatchException(String expected, String actual) {
        super(ErrorCode.CURRENCY_MISMATCH,
                "Expected an amount in %s but received %s".formatted(expected, actual));
    }
}
