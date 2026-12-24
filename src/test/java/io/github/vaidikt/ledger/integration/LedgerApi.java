package io.github.vaidikt.ledger.integration;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.vaidikt.ledger.account.web.AccountResponse;
import io.github.vaidikt.ledger.ledger.web.ReconciliationResponses.AccountReconciliationResponse;
import io.github.vaidikt.ledger.ledger.web.ReconciliationResponses.CurrencyReconciliationResponse;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/** Small HTTP client for the ledger API, so tests read like the calls a real client makes. */
class LedgerApi {

    private final TestRestTemplate http;

    LedgerApi(TestRestTemplate http) {
        this.http = http;
    }

    AccountResponse openAccount(String owner, String currency) {
        ResponseEntity<AccountResponse> response = http.postForEntity("/api/v1/accounts",
                Map.of("ownerName", owner, "currency", currency), AccountResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody();
    }

    AccountResponse account(UUID accountId) {
        return http.getForObject("/api/v1/accounts/{id}", AccountResponse.class, accountId);
    }

    BigDecimal balance(UUID accountId) {
        return account(accountId).balance();
    }

    ResponseEntity<JsonNode> deposit(String key, UUID accountId, String amount, String currency) {
        Map<String, Object> body = new HashMap<>();
        body.put("accountId", accountId);
        body.put("amount", new BigDecimal(amount));
        body.put("currency", currency);
        body.put("reference", "Test deposit");
        return post("/api/v1/deposits", key, body);
    }

    ResponseEntity<JsonNode> transfer(String key, UUID from, UUID to, String amount, String currency) {
        Map<String, Object> body = new HashMap<>();
        body.put("sourceAccountId", from);
        body.put("destinationAccountId", to);
        body.put("amount", new BigDecimal(amount));
        body.put("currency", currency);
        body.put("reference", "Test transfer");
        return post("/api/v1/transfers", key, body);
    }

    ResponseEntity<JsonNode> reverse(String key, UUID transferId, String reason) {
        return post("/api/v1/transfers/" + transferId + "/reversal", key, Map.of("reason", reason));
    }

    ResponseEntity<JsonNode> getTransfer(UUID transferId) {
        return http.getForEntity("/api/v1/transfers/{id}", JsonNode.class, transferId);
    }

    AccountReconciliationResponse reconcile(UUID accountId) {
        return http.getForObject("/api/v1/accounts/{id}/reconciliation", AccountReconciliationResponse.class,
                accountId);
    }

    CurrencyReconciliationResponse reconcileCurrency(String currency) {
        return http.getForObject("/api/v1/ledger/reconciliation?currency={c}", CurrencyReconciliationResponse.class,
                currency);
    }

    /** Opens an account and funds it with a deposit. */
    AccountResponse fundedAccount(String owner, String amount) {
        AccountResponse account = openAccount(owner, "INR");
        ResponseEntity<JsonNode> deposit = deposit(newKey(), account.id(), amount, "INR");
        assertThat(deposit.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return account;
    }

    static String newKey() {
        return UUID.randomUUID().toString();
    }

    private ResponseEntity<JsonNode> post(String path, String key, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (key != null) {
            headers.set("Idempotency-Key", key);
        }
        return http.postForEntity(path, new HttpEntity<>(body, headers), JsonNode.class);
    }
}
