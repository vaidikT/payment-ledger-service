package io.github.vaidikt.ledger.integration;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.lifecycle.Startables;

/**
 * Base class for integration tests. Starts real PostgreSQL and Kafka containers once per test run
 * and boots the full application against them on a random port.
 * <p>
 * Every subclass shares one Spring context and one pair of containers, so tests must not depend on
 * an empty database: each test opens its own accounts.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "ledger.outbox.poll-interval-ms=200")
public abstract class IntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.8.0");

    static {
        Startables.deepStart(POSTGRES, KAFKA).join();
    }

    @Autowired
    protected TestRestTemplate http;

    protected LedgerApi api() {
        return new LedgerApi(http);
    }
}
