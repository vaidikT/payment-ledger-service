package io.github.vaidikt.ledger.account.web;

import java.net.URI;
import java.util.UUID;

import io.github.vaidikt.ledger.account.application.AccountService;
import io.github.vaidikt.ledger.account.domain.Account;
import io.github.vaidikt.ledger.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Tag(name = "Accounts")
@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @Operation(summary = "Open a customer account with a zero balance")
    @PostMapping
    public ResponseEntity<AccountResponse> open(@Valid @RequestBody OpenAccountRequest request) {
        Account account = accountService.open(request.ownerName(), request.currency());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(account.getId())
                .toUri();
        return ResponseEntity.created(location).body(AccountResponse.from(account));
    }

    @Operation(summary = "Get an account and its current balance")
    @GetMapping("/{accountId}")
    public AccountResponse get(@PathVariable UUID accountId) {
        return AccountResponse.from(accountService.get(accountId));
    }

    @Operation(summary = "List accounts, newest first")
    @GetMapping
    public PageResponse<AccountResponse> list(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.from(accountService.list(pageable).map(AccountResponse::from));
    }

    @Operation(summary = "Freeze an account so no money can move in or out")
    @PostMapping("/{accountId}/freeze")
    public AccountResponse freeze(@PathVariable UUID accountId) {
        return AccountResponse.from(accountService.freeze(accountId));
    }

    @Operation(summary = "Unfreeze a frozen account")
    @PostMapping("/{accountId}/unfreeze")
    public AccountResponse unfreeze(@PathVariable UUID accountId) {
        return AccountResponse.from(accountService.unfreeze(accountId));
    }
}
