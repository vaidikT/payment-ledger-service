package io.github.vaidikt.ledger.transfer.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import io.github.vaidikt.ledger.transfer.domain.Transfer;
import io.github.vaidikt.ledger.transfer.domain.TransferType;

/** JSON payload published to Kafka for every new transfer. */
public record TransferEvent(
        UUID transferId,
        TransferType type,
        UUID sourceAccountId,
        UUID destinationAccountId,
        BigDecimal amount,
        String currency,
        String reference,
        UUID reversalOf,
        Instant occurredAt
) {

    static final String AGGREGATE_TYPE = "Transfer";

    static TransferEvent from(Transfer transfer) {
        return new TransferEvent(
                transfer.getId(),
                transfer.type(),
                transfer.sourceAccountId(),
                transfer.destinationAccountId(),
                transfer.amount().displayAmount(),
                transfer.amount().currencyCode(),
                transfer.reference(),
                transfer.reversalOf(),
                transfer.createdAt());
    }

    static String eventType(Transfer transfer) {
        return switch (transfer.type()) {
            case DEPOSIT -> "DepositCompleted";
            case TRANSFER -> "TransferCompleted";
            case REVERSAL -> "TransferReversed";
        };
    }
}
