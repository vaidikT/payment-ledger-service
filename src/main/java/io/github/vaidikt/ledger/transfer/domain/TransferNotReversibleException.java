package io.github.vaidikt.ledger.transfer.domain;

import java.util.UUID;

import io.github.vaidikt.ledger.shared.error.DomainException;
import io.github.vaidikt.ledger.shared.error.ErrorCode;

public class TransferNotReversibleException extends DomainException {

    public TransferNotReversibleException(UUID transferId, String reason) {
        super(ErrorCode.TRANSFER_NOT_REVERSIBLE, "Transfer %s cannot be reversed: %s".formatted(transferId, reason));
    }
}
