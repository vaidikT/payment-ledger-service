package io.github.vaidikt.ledger.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");

    @Mock
    private IdempotencyRepository records;

    private IdempotencyService service;

    @BeforeEach
    void setUp() {
        service = new IdempotencyService(records, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void unknownKeyHasNoPreviousResult() {
        when(records.findById("new-key")).thenReturn(Optional.empty());

        assertThat(service.findPreviousResult("new-key", "fp")).isEmpty();
    }

    @Test
    void sameKeyAndSameRequestReturnsThePreviousTransfer() {
        UUID transferId = UUID.randomUUID();
        when(records.findById("k1")).thenReturn(Optional.of(new IdempotencyRecord("k1", "fp", transferId, NOW)));

        assertThat(service.findPreviousResult("k1", "fp")).contains(transferId);
    }

    @Test
    void sameKeyWithADifferentRequestIsRejected() {
        when(records.findById("k1"))
                .thenReturn(Optional.of(new IdempotencyRecord("k1", "fp-original", UUID.randomUUID(), NOW)));

        assertThatThrownBy(() -> service.findPreviousResult("k1", "fp-different"))
                .isInstanceOf(IdempotencyKeyReusedException.class);
    }

    @Test
    void remembersTheKeyWithItsFingerprint() {
        UUID transferId = UUID.randomUUID();

        service.remember("k1", "fp", transferId);

        verify(records).saveAndFlush(argThat((IdempotencyRecord record) ->
                record.getId().equals("k1")
                        && record.requestFingerprint().equals("fp")
                        && record.transferId().equals(transferId)));
    }

    @Test
    void rejectsMissingOverlongOrBlankKeys() {
        assertThatThrownBy(() -> service.findPreviousResult(null, "fp")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.findPreviousResult("", "fp")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.findPreviousResult("has space", "fp"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.findPreviousResult("x".repeat(81), "fp"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void fingerprintIgnoresAmountScaleButNotAmountValue() {
        UUID account = UUID.randomUUID();

        String tenRupees = RequestFingerprint.of("DEPOSIT", account, new BigDecimal("10"), "INR", null);
        String tenRupeesTwoDecimals = RequestFingerprint.of("DEPOSIT", account, new BigDecimal("10.00"), "INR", null);
        String elevenRupees = RequestFingerprint.of("DEPOSIT", account, new BigDecimal("11"), "INR", null);

        assertThat(tenRupees).hasSize(64).isEqualTo(tenRupeesTwoDecimals).isNotEqualTo(elevenRupees);
    }
}
