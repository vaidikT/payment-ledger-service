package io.github.vaidikt.ledger.account.domain;

public enum AccountType {

    /** Belongs to a customer. Can never go below zero. */
    CUSTOMER,

    /**
     * Settlement account, one per currency. It is the counterparty for money entering the ledger,
     * so its balance goes negative and keeps the ledger summing to zero.
     */
    SYSTEM
}
