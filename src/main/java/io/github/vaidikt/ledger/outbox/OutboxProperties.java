package io.github.vaidikt.ledger.outbox;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings under {@code ledger.outbox} in application.yml. */
@ConfigurationProperties(prefix = "ledger.outbox")
public record OutboxProperties(
        boolean relayEnabled,
        String topic,
        long pollIntervalMs,
        int batchSize,
        Duration sendTimeout
) {
}
