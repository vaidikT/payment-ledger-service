package io.github.vaidikt.ledger.transfer.domain;

public enum TransferStatus {
    COMPLETED,
    /** A later REVERSAL transfer has moved the money back. The original entries stay untouched. */
    REVERSED
}
