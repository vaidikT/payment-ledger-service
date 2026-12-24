package io.github.vaidikt.ledger.ledger.web;

import java.util.UUID;

import io.github.vaidikt.ledger.ledger.application.LedgerQueryService;
import io.github.vaidikt.ledger.ledger.web.ReconciliationResponses.AccountReconciliationResponse;
import io.github.vaidikt.ledger.ledger.web.ReconciliationResponses.CurrencyReconciliationResponse;
import io.github.vaidikt.ledger.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Ledger")
@RestController
public class LedgerController {

    private final LedgerQueryService ledger;

    public LedgerController(LedgerQueryService ledger) {
        this.ledger = ledger;
    }

    @Operation(summary = "Account statement: ledger entries, newest first")
    @GetMapping("/api/v1/accounts/{accountId}/entries")
    public PageResponse<LedgerEntryResponse> statement(
            @PathVariable UUID accountId,
            @PageableDefault(size = 50, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.from(ledger.statement(accountId, pageable).map(LedgerEntryResponse::from));
    }

    @Operation(summary = "Check that an account's cached balance matches its ledger entries")
    @GetMapping("/api/v1/accounts/{accountId}/reconciliation")
    public AccountReconciliationResponse reconcileAccount(@PathVariable UUID accountId) {
        return AccountReconciliationResponse.from(ledger.reconcileAccount(accountId));
    }

    @Operation(summary = "Check that all entries and balances in a currency add up to zero")
    @GetMapping("/api/v1/ledger/reconciliation")
    public CurrencyReconciliationResponse reconcileCurrency(
            @RequestParam @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO 4217 code") String currency) {
        return CurrencyReconciliationResponse.from(ledger.reconcileCurrency(currency));
    }
}
