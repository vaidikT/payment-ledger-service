package io.github.vaidikt.ledger.shared.error;

/**
 * Base class for business-rule violations. Each subclass maps to exactly one {@link ErrorCode},
 * which the {@link GlobalExceptionHandler} turns into an RFC 7807 problem response.
 */
public abstract class DomainException extends RuntimeException {

    private final ErrorCode errorCode;

    protected DomainException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }
}
