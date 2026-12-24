package io.github.vaidikt.ledger.transfer.web;

import java.net.URI;
import java.util.UUID;

import io.github.vaidikt.ledger.ledger.application.LedgerQueryService;
import io.github.vaidikt.ledger.transfer.application.TransferService;
import io.github.vaidikt.ledger.transfer.application.TransferService.DepositCommand;
import io.github.vaidikt.ledger.transfer.application.TransferService.TransferCommand;
import io.github.vaidikt.ledger.transfer.application.TransferService.TransferResult;
import io.github.vaidikt.ledger.transfer.domain.Transfer;
import io.github.vaidikt.ledger.transfer.web.TransferRequests.DepositRequest;
import io.github.vaidikt.ledger.transfer.web.TransferRequests.ReversalRequest;
import io.github.vaidikt.ledger.transfer.web.TransferRequests.TransferRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Write endpoints require an {@code Idempotency-Key} header. Sending the same key and body again
 * returns the original result (200 with {@code Idempotent-Replayed: true}) instead of moving money twice.
 */
@Tag(name = "Transfers")
@RestController
public class TransferController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final String REPLAYED_HEADER = "Idempotent-Replayed";

    private final TransferService transferService;
    private final LedgerQueryService ledger;

    public TransferController(TransferService transferService, LedgerQueryService ledger) {
        this.transferService = transferService;
        this.ledger = ledger;
    }

    @Operation(summary = "Deposit money into a customer account")
    @PostMapping("/api/v1/deposits")
    public ResponseEntity<TransferResponse> deposit(
            @Parameter(description = "Unique key per operation; reuse it only to retry") @RequestHeader(IDEMPOTENCY_KEY) String idempotencyKey,
            @Valid @RequestBody DepositRequest request) {
        TransferResult result = transferService.deposit(idempotencyKey,
                new DepositCommand(request.accountId(), request.amount(), request.currency(), request.reference()));
        return respond(result);
    }

    @Operation(summary = "Transfer money between two customer accounts")
    @PostMapping("/api/v1/transfers")
    public ResponseEntity<TransferResponse> transfer(
            @Parameter(description = "Unique key per operation; reuse it only to retry") @RequestHeader(IDEMPOTENCY_KEY) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        TransferResult result = transferService.transfer(idempotencyKey, new TransferCommand(
                request.sourceAccountId(), request.destinationAccountId(), request.amount(), request.currency(),
                request.reference()));
        return respond(result);
    }

    @Operation(summary = "Reverse a deposit or transfer by moving the money back")
    @PostMapping("/api/v1/transfers/{transferId}/reversal")
    public ResponseEntity<TransferResponse> reverse(
            @Parameter(description = "Unique key per operation; reuse it only to retry") @RequestHeader(IDEMPOTENCY_KEY) String idempotencyKey,
            @PathVariable UUID transferId,
            @Valid @RequestBody(required = false) ReversalRequest request) {
        String reason = request == null ? null : request.reason();
        return respond(transferService.reverse(idempotencyKey, transferId, reason));
    }

    @Operation(summary = "Get a transfer with its ledger entries")
    @GetMapping("/api/v1/transfers/{transferId}")
    public TransferResponse get(@PathVariable UUID transferId) {
        return toResponse(transferService.get(transferId));
    }

    private ResponseEntity<TransferResponse> respond(TransferResult result) {
        TransferResponse body = toResponse(result.transfer());
        if (result.replayed()) {
            return ResponseEntity.ok().header(REPLAYED_HEADER, "true").body(body);
        }
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/transfers/{id}")
                .buildAndExpand(result.transfer().getId())
                .toUri();
        return ResponseEntity.created(location).body(body);
    }

    private TransferResponse toResponse(Transfer transfer) {
        return TransferResponse.from(transfer, ledger.entriesForTransfer(transfer.getId()));
    }
}
