package io.github.vaidikt.ledger.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class OutboxRelayTest {

    private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");

    @Mock
    private OutboxRepository events;
    @Mock
    private KafkaTemplate<String, String> kafka;
    @Mock
    private TransactionTemplate transactionTemplate;

    private OutboxRelay relay;

    @BeforeEach
    void setUp() {
        OutboxProperties properties = new OutboxProperties(true, "ledger.transfers", 1000, 100, Duration.ofSeconds(5));
        relay = new OutboxRelay(events, kafka, properties, transactionTemplate, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static OutboxEvent event(String type) {
        return OutboxEvent.create("Transfer", UUID.randomUUID(), type, "{\"type\":\"" + type + "\"}", NOW);
    }

    private static CompletableFuture<SendResult<String, String>> accepted() {
        return CompletableFuture.completedFuture(null);
    }

    @Test
    void publishesEachEventKeyedByAggregateAndMarksItPublished() {
        OutboxEvent first = event("DepositCompleted");
        OutboxEvent second = event("TransferCompleted");
        when(events.lockNextBatch(100)).thenReturn(List.of(first, second));
        when(kafka.send(any(ProducerRecord.class))).thenReturn(accepted());

        int published = relay.publishBatch();

        assertThat(published).isEqualTo(2);
        assertThat(first.publishedAt()).isEqualTo(NOW);
        assertThat(second.publishedAt()).isEqualTo(NOW);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<ProducerRecord<String, String>> sent = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafka, org.mockito.Mockito.times(2)).send(sent.capture());
        ProducerRecord<String, String> record = sent.getAllValues().get(0);
        assertThat(record.topic()).isEqualTo("ledger.transfers");
        assertThat(record.key()).isEqualTo(first.aggregateId().toString());
        assertThat(record.value()).isEqualTo(first.payload());
        assertThat(new String(record.headers().lastHeader("eventType").value(), StandardCharsets.UTF_8))
                .isEqualTo("DepositCompleted");
        assertThat(new String(record.headers().lastHeader("eventId").value(), StandardCharsets.UTF_8))
                .isEqualTo(first.getId().toString());
    }

    @Test
    void stopsAtTheFirstFailureSoOrderIsKept() {
        OutboxEvent first = event("DepositCompleted");
        OutboxEvent second = event("TransferCompleted");
        OutboxEvent third = event("TransferReversed");
        when(events.lockNextBatch(100)).thenReturn(List.of(first, second, third));
        when(kafka.send(any(ProducerRecord.class)))
                .thenReturn(accepted())
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker down")));

        int published = relay.publishBatch();

        assertThat(published).isEqualTo(1);
        assertThat(first.isPublished()).isTrue();
        assertThat(second.isPublished()).isFalse();
        assertThat(third.isPublished()).isFalse();
    }

    @Test
    void emptyBatchPublishesNothing() {
        when(events.lockNextBatch(100)).thenReturn(List.of());

        assertThat(relay.publishBatch()).isZero();
    }
}
