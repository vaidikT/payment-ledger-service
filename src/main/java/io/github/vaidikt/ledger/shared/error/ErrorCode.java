package io.github.vaidikt.ledger.shared.error;

import org.springframework.http.HttpStatus;

/**
 * Stable, machine-readable error codes returned in every error response.
 * Clients should branch on {@code code}, never on the human-readable message.
 */
public enum ErrorCode {

    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Request validation failed"),
    ACCOUNT_NOT_FOUND(HttpStatus.NOT_FOUND, "Account not found"),
    TRANSFER_NOT_FOUND(HttpStatus.NOT_FOUND, "Transfer not found"),
    UNSUPPORTED_CURRENCY(HttpStatus.UNPROCESSABLE_ENTITY, "Currency not supported"),
    CURRENCY_MISMATCH(HttpStatus.UNPROCESSABLE_ENTITY, "Currency mismatch"),
    ACCOUNT_NOT_ACTIVE(HttpStatus.UNPROCESSABLE_ENTITY, "Account is not active"),
    INVALID_ACCOUNT_STATE(HttpStatus.CONFLICT, "Account state does not allow this operation"),
    INSUFFICIENT_FUNDS(HttpStatus.UNPROCESSABLE_ENTITY, "Insufficient funds"),
    INVALID_TRANSFER(HttpStatus.UNPROCESSABLE_ENTITY, "Invalid transfer"),
    IDEMPOTENCY_KEY_REUSED(HttpStatus.UNPROCESSABLE_ENTITY, "Idempotency key reused with a different request"),
    TRANSFER_NOT_REVERSIBLE(HttpStatus.CONFLICT, "Transfer cannot be reversed"),
    CONCURRENT_MODIFICATION(HttpStatus.CONFLICT, "Concurrent modification");

    private final HttpStatus status;
    private final String title;

    ErrorCode(HttpStatus status, String title) {
        this.status = status;
        this.title = title;
    }

    public HttpStatus status() {
        return status;
    }

    public String title() {
        return title;
    }

    public String slug() {
        return name().toLowerCase().replace('_', '-');
    }
}
