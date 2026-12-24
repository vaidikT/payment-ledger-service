package io.github.vaidikt.ledger.ledger.web;

import java.math.BigDecimal;
import java.util.UUID;

import io.github.vaidikt.ledger.ledger.application.LedgerQueryService.AccountReconciliation;
import io.github.vaidikt.ledger.ledger.application.LedgerQueryService.CurrencyReconciliation;

/** JSON shapes for the reconciliation endpoints. */
public final class ReconciliationResponses {

    private ReconciliationResponses() {
    }

    public record AccountReconciliationResponse(
            UUID accountId,
            String currency,
            BigDecimal cachedBalance,
            BigDecimal ledgerBalance,
            boolean consistent
    ) {
        public static AccountReconciliationResponse from(AccountReconciliation result) {
            return new AccountReconciliationResponse(
                    result.accountId(),
                    result.cachedBalance().currencyCode(),
                    result.cachedBalance().displayAmount(),
                    result.ledgerBalance().displayAmount(),
                    result.consistent());
        }
    }

    public record CurrencyReconciliationResponse(
            String currency,
            BigDecimal entriesTotal,
            BigDecimal balancesTotal,
            boolean balanced
    ) {
        public static CurrencyReconciliationResponse from(CurrencyReconciliation result) {
            return new CurrencyReconciliationResponse(
                    result.currency(),
                    result.entriesTotal().displayAmount(),
                    result.balancesTotal().displayAmount(),
                    result.balanced());
        }
    }
}
