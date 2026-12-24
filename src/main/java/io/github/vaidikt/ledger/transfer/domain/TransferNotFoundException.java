package io.github.vaidikt.ledger.transfer.domain;

import java.util.UUID;

import io.github.vaidikt.ledger.shared.error.DomainException;
import io.github.vaidikt.ledger.shared.error.ErrorCode;

public class TransferNotFoundException extends DomainException {

    public TransferNotFoundException(UUID transferId) {
        super(ErrorCode.TRANSFER_NOT_FOUND, "Transfer %s does not exist".formatted(transferId));
    }
}
