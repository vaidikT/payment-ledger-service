package io.github.vaidikt.ledger.ledger.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import io.github.vaidikt.ledger.ledger.domain.EntryDirection;
import io.github.vaidikt.ledger.ledger.domain.LedgerEntry;

public record LedgerEntryResponse(
        UUID id,
        UUID transferId,
        EntryDirection direction,
        BigDecimal amount,
        String currency,
        BigDecimal balanceAfter,
        Instant createdAt
) {

    public static LedgerEntryResponse from(LedgerEntry entry) {
        return new LedgerEntryResponse(
                entry.getId(),
                entry.transferId(),
                entry.direction(),
                entry.amount().displayAmount(),
                entry.amount().currencyCode(),
                entry.balanceAfter().displayAmount(),
                entry.createdAt());
    }
}
