package io.github.vaidikt.ledger.integration;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.vaidikt.ledger.account.web.AccountResponse;
import io.github.vaidikt.ledger.outbox.OutboxRepository;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;

import static io.github.vaidikt.ledger.integration.LedgerApi.newKey;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** The outbox relay publishes committed transfers to a real Kafka broker. */
class OutboxKafkaIT extends IntegrationTest {

    @Autowired
    private OutboxRepository outbox;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${ledger.outbox.topic}")
    private String topic;

    private KafkaConsumer<String, String> consumer;

    @BeforeEach
    void subscribe() {
        consumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "it-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class));
        consumer.subscribe(List.of(topic));
    }

    @AfterEach
    void close() {
        consumer.close();
    }

    @Test
    @DisplayName("a deposit and a transfer are published to Kafka with their event type and id")
    void transfersArePublished() throws Exception {
        LedgerApi api = api();
        AccountResponse from = api.openAccount("Kafka Sender", "INR");
        AccountResponse to = api.openAccount("Kafka Receiver", "INR");
        UUID depositId = id(api.deposit(newKey(), from.id(), "300", "INR").getBody());
        UUID transferId = id(api.transfer(newKey(), from.id(), to.id(), "120", "INR").getBody());

        List<ConsumerRecord<String, String>> received = new ArrayList<>();
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            consumer.poll(Duration.ofMillis(500)).forEach(received::add);
            assertThat(received).extracting(ConsumerRecord::key)
                    .contains(depositId.toString(), transferId.toString());
        });

        ConsumerRecord<String, String> transferEvent = received.stream()
                .filter(record -> record.key().equals(transferId.toString()))
                .findFirst()
                .orElseThrow();
        assertThat(header(transferEvent, "eventType")).isEqualTo("TransferCompleted");
        assertThat(header(transferEvent, "eventId")).isNotBlank();

        JsonNode payload = objectMapper.readTree(transferEvent.value());
        assertThat(payload.get("transferId").asText()).isEqualTo(transferId.toString());
        assertThat(payload.get("sourceAccountId").asText()).isEqualTo(from.id().toString());
        assertThat(payload.get("destinationAccountId").asText()).isEqualTo(to.id().toString());
        assertThat(payload.get("amount").decimalValue()).isEqualByComparingTo("120");
        assertThat(payload.get("currency").asText()).isEqualTo("INR");

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(() -> assertThat(outbox.countByPublishedAtIsNull()).isZero());
    }

    private static UUID id(JsonNode transfer) {
        return UUID.fromString(transfer.get("id").asText());
    }

    private static String header(ConsumerRecord<String, String> record, String name) {
        Header header = record.headers().lastHeader(name);
        return header == null ? null : new String(header.value(), StandardCharsets.UTF_8);
    }
}
