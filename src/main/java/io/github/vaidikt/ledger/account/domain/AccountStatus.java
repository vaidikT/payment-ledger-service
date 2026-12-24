package io.github.vaidikt.ledger.account.domain;

public enum AccountStatus {
    ACTIVE,
    /** Temporarily blocked, for example during a fraud review. No money can move in or out. */
    FROZEN,
    CLOSED
}
