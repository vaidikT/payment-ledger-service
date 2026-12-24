package io.github.vaidikt.ledger.transfer.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.github.vaidikt.ledger.ledger.domain.LedgerEntry;
import io.github.vaidikt.ledger.ledger.web.LedgerEntryResponse;
import io.github.vaidikt.ledger.transfer.domain.Transfer;
import io.github.vaidikt.ledger.transfer.domain.TransferStatus;
import io.github.vaidikt.ledger.transfer.domain.TransferType;

public record TransferResponse(
        UUID id,
        TransferType type,
        TransferStatus status,
        UUID sourceAccountId,
        UUID destinationAccountId,
        BigDecimal amount,
        String currency,
        String reference,
        UUID reversalOf,
        Instant createdAt,
        List<LedgerEntryResponse> entries
) {

    public static TransferResponse from(Transfer transfer, List<LedgerEntry> entries) {
        return new TransferResponse(
                transfer.getId(),
                transfer.type(),
                transfer.status(),
                transfer.sourceAccountId(),
                transfer.destinationAccountId(),
                transfer.amount().displayAmount(),
                transfer.amount().currencyCode(),
                transfer.reference(),
                transfer.reversalOf(),
                transfer.createdAt(),
                entries.stream().map(LedgerEntryResponse::from).toList());
    }
}
