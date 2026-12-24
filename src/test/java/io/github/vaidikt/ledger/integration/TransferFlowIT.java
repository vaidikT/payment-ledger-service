package io.github.vaidikt.ledger.integration;

import java.math.BigDecimal;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.vaidikt.ledger.account.web.AccountResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static io.github.vaidikt.ledger.integration.LedgerApi.newKey;
import static org.assertj.core.api.Assertions.assertThat;

/** End-to-end flows over HTTP against real PostgreSQL: the API, Flyway schema and SQL constraints together. */
class TransferFlowIT extends IntegrationTest {

    @Test
    @DisplayName("deposit, transfer and reversal keep balances right and the ledger at zero")
    void fullFlow() {
        LedgerApi api = api();
        AccountResponse asha = api.openAccount("Asha Mehta", "INR");
        AccountResponse ravi = api.openAccount("Ravi Shah", "INR");

        ResponseEntity<JsonNode> deposit = api.deposit(newKey(), asha.id(), "1000.00", "INR");
        assertThat(deposit.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(deposit.getHeaders().getLocation()).isNotNull();
        assertThat(deposit.getBody().get("type").asText()).isEqualTo("DEPOSIT");
        assertThat(deposit.getBody().get("entries")).hasSize(2);

        ResponseEntity<JsonNode> transfer = api.transfer(newKey(), asha.id(), ravi.id(), "250.50", "INR");
        assertThat(transfer.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        UUID transferId = UUID.fromString(transfer.getBody().get("id").asText());

        assertThat(api.balance(asha.id())).isEqualByComparingTo("749.50");
        assertThat(api.balance(ravi.id())).isEqualByComparingTo("250.50");

        ResponseEntity<JsonNode> reversal = api.reverse(newKey(), transferId, "Customer dispute");
        assertThat(reversal.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(reversal.getBody().get("type").asText()).isEqualTo("REVERSAL");
        assertThat(reversal.getBody().get("reversalOf").asText()).isEqualTo(transferId.toString());

        assertThat(api.balance(asha.id())).isEqualByComparingTo("1000.00");
        assertThat(api.balance(ravi.id())).isEqualByComparingTo("0.00");
        assertThat(api.getTransfer(transferId).getBody().get("status").asText()).isEqualTo("REVERSED");

        assertThat(api.reconcile(asha.id()).consistent()).isTrue();
        assertThat(api.reconcile(ravi.id()).consistent()).isTrue();
        assertThat(api.reconcileCurrency("INR").balanced()).isTrue();
        assertThat(api.reconcileCurrency("INR").entriesTotal()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("retrying with the same Idempotency-Key returns the first result and moves money once")
    void idempotentRetry() {
        LedgerApi api = api();
        AccountResponse account = api.openAccount("Retry Customer", "INR");
        String key = newKey();

        ResponseEntity<JsonNode> first = api.deposit(key, account.id(), "500", "INR");
        ResponseEntity<JsonNode> retry = api.deposit(key, account.id(), "500.00", "INR");

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(retry.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(retry.getHeaders().getFirst("Idempotent-Replayed")).isEqualTo("true");
        assertThat(retry.getBody().get("id")).isEqualTo(first.getBody().get("id"));
        assertThat(api.balance(account.id())).isEqualByComparingTo("500.00");
    }

    @Test
    @DisplayName("reusing an Idempotency-Key for a different request is rejected")
    void keyReuseRejected() {
        LedgerApi api = api();
        AccountResponse account = api.openAccount("Key Reuse", "INR");
        String key = newKey();
        api.deposit(key, account.id(), "100", "INR");

        ResponseEntity<JsonNode> response = api.deposit(key, account.id(), "999", "INR");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(response.getBody().get("code").asText()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
        assertThat(api.balance(account.id())).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("a transfer larger than the balance is rejected and nothing is written")
    void overdraftRejected() {
        LedgerApi api = api();
        AccountResponse from = api.fundedAccount("Low Balance", "100");
        AccountResponse to = api.openAccount("Receiver", "INR");

        ResponseEntity<JsonNode> response = api.transfer(newKey(), from.id(), to.id(), "100.01", "INR");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(response.getBody().get("code").asText()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(api.balance(from.id())).isEqualByComparingTo("100.00");
        assertThat(api.balance(to.id())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("a frozen account cannot receive money")
    void frozenAccountRejected() {
        LedgerApi api = api();
        AccountResponse from = api.fundedAccount("Sender", "100");
        AccountResponse to = api.openAccount("Frozen", "INR");
        http.postForEntity("/api/v1/accounts/{id}/freeze", null, JsonNode.class, to.id());

        ResponseEntity<JsonNode> response = api.transfer(newKey(), from.id(), to.id(), "10", "INR");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(response.getBody().get("code").asText()).isEqualTo("ACCOUNT_NOT_ACTIVE");
    }

    @Test
    @DisplayName("a transfer cannot be reversed twice")
    void doubleReversalRejected() {
        LedgerApi api = api();
        AccountResponse from = api.fundedAccount("Twice", "100");
        AccountResponse to = api.openAccount("Twice Receiver", "INR");
        UUID transferId = UUID.fromString(
                api.transfer(newKey(), from.id(), to.id(), "40", "INR").getBody().get("id").asText());
        api.reverse(newKey(), transferId, "first");

        ResponseEntity<JsonNode> second = api.reverse(newKey(), transferId, "second");

        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(second.getBody().get("code").asText()).isEqualTo("TRANSFER_NOT_REVERSIBLE");
    }

    @Test
    @DisplayName("a missing Idempotency-Key header and an invalid body return 400")
    void badRequests() {
        LedgerApi api = api();
        AccountResponse account = api.openAccount("Validation", "INR");

        assertThat(api.deposit(null, account.id(), "10", "INR").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        ResponseEntity<JsonNode> invalid = api.deposit(newKey(), account.id(), "-5", "inr");
        assertThat(invalid.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(invalid.getBody().get("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(invalid.getBody().get("errors").has("amount")).isTrue();
        assertThat(invalid.getBody().get("errors").has("currency")).isTrue();
    }
}
