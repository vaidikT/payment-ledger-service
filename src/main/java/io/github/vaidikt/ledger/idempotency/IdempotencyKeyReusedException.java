package io.github.vaidikt.ledger.idempotency;

import io.github.vaidikt.ledger.shared.error.DomainException;
import io.github.vaidikt.ledger.shared.error.ErrorCode;

public class IdempotencyKeyReusedException extends DomainException {

    public IdempotencyKeyReusedException(String key) {
        super(ErrorCode.IDEMPOTENCY_KEY_REUSED,
                "Idempotency-Key '%s' was already used for a different request. Use a new key for a new operation."
                        .formatted(key));
    }
}
