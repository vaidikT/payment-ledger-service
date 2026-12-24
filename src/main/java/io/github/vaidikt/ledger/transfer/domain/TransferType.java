package io.github.vaidikt.ledger.transfer.domain;

public enum TransferType {
    /** Money entering the ledger: settlement account to customer account. */
    DEPOSIT,
    /** Money moving between two customer accounts. */
    TRANSFER,
    /** Undoes an earlier deposit or transfer by moving the same amount back. */
    REVERSAL
}
