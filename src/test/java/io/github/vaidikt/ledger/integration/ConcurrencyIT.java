package io.github.vaidikt.ledger.integration;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import io.github.vaidikt.ledger.account.web.AccountResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

import static io.github.vaidikt.ledger.integration.LedgerApi.newKey;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Many requests at the same moment against real PostgreSQL row locks.
 * These are the cases unit tests with mocks cannot prove.
 */
class ConcurrencyIT extends IntegrationTest {

    private static final int THREADS = 8;

    private ExecutorService pool;

    @BeforeEach
    void startPool() {
        pool = Executors.newFixedThreadPool(THREADS);
    }

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
    }

    @Test
    @DisplayName("concurrent transfers in both directions never deadlock and never lose money")
    void opposingTransfersDoNotDeadlock() throws Exception {
        LedgerApi api = api();
        AccountResponse a = api.fundedAccount("Account A", "10000");
        AccountResponse b = api.fundedAccount("Account B", "10000");

        List<Callable<HttpStatusCode>> calls = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            boolean aToB = i % 2 == 0;
            calls.add(() -> api.transfer(newKey(), aToB ? a.id() : b.id(), aToB ? b.id() : a.id(), "10", "INR")
                    .getStatusCode());
        }

        List<HttpStatusCode> statuses = runTogether(calls);

        assertThat(statuses).allMatch(status -> status.equals(HttpStatus.CREATED));
        assertThat(api.balance(a.id())).isEqualByComparingTo("10000.00");
        assertThat(api.balance(b.id())).isEqualByComparingTo("10000.00");
        assertThat(api.reconcile(a.id()).consistent()).isTrue();
        assertThat(api.reconcile(b.id()).consistent()).isTrue();
    }

    @Test
    @DisplayName("concurrent withdrawals cannot overdraw an account")
    void noOverdraftUnderConcurrency() throws Exception {
        LedgerApi api = api();
        AccountResponse source = api.fundedAccount("Race Source", "100");
        AccountResponse target = api.openAccount("Race Target", "INR");

        List<Callable<HttpStatusCode>> calls = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            calls.add(() -> api.transfer(newKey(), source.id(), target.id(), "30", "INR").getStatusCode());
        }

        List<HttpStatusCode> statuses = runTogether(calls);

        // 100 / 30 = 3 transfers fit; the other 7 must be refused.
        assertThat(statuses).filteredOn(status -> status.equals(HttpStatus.CREATED)).hasSize(3);
        assertThat(statuses).filteredOn(status -> status.equals(HttpStatus.UNPROCESSABLE_ENTITY)).hasSize(7);
        assertThat(api.balance(source.id())).isEqualByComparingTo("10.00");
        assertThat(api.balance(target.id())).isEqualByComparingTo("90.00");
    }

    @Test
    @DisplayName("the same Idempotency-Key sent concurrently creates exactly one transfer")
    void concurrentDuplicatesCreateOneTransfer() throws Exception {
        LedgerApi api = api();
        AccountResponse account = api.openAccount("Duplicate Clicks", "INR");
        String key = newKey();

        List<Callable<HttpStatusCode>> calls = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            calls.add(() -> api.deposit(key, account.id(), "250", "INR").getStatusCode());
        }

        List<HttpStatusCode> statuses = runTogether(calls);

        // One request wins. The rest either replay its result (200) or lose the race on the key (409, safe to retry).
        assertThat(statuses).filteredOn(status -> status.equals(HttpStatus.CREATED)).hasSize(1);
        assertThat(statuses).allMatch(status -> status.equals(HttpStatus.CREATED)
                || status.equals(HttpStatus.OK)
                || status.equals(HttpStatus.CONFLICT));
        assertThat(api.balance(account.id())).isEqualByComparingTo("250.00");

        // A client retrying after a 409 gets the original result.
        assertThat(api.deposit(key, account.id(), "250", "INR").getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    /** Starts all calls at the same instant and waits for every result. */
    private <T> List<T> runTogether(List<Callable<T>> calls) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        for (Callable<T> call : calls) {
            futures.add(pool.submit(() -> {
                start.await();
                return call.call();
            }));
        }
        start.countDown();
        List<T> results = new ArrayList<>();
        for (Future<T> future : futures) {
            results.add(future.get(60, TimeUnit.SECONDS));
        }
        return results;
    }
}
