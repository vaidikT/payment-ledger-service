package io.github.vaidikt.ledger.ledger.domain;

import java.math.BigDecimal;

public enum EntryDirection {

    /** Money leaves the account. */
    DEBIT,

    /** Money enters the account. */
    CREDIT;

    /** The entry's effect on the account balance: positive for credits, negative for debits. */
    public BigDecimal signed(BigDecimal amount) {
        return this == CREDIT ? amount : amount.negate();
    }
}
