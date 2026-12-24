package io.github.vaidikt.ledger.idempotency;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Makes write endpoints safe to retry.
 * <p>
 * Flow inside the caller's transaction:
 * <ol>
 *   <li>{@link #findPreviousResult} - a known key with the same request returns the earlier transfer;
 *       the same key with a different request is rejected.</li>
 *   <li>{@link #remember} - after the transfer row is written, the key is inserted and flushed straight away.
 *       If two identical requests race, the primary key makes the second one fail before any money moves,
 *       and the client's retry then receives the stored result.</li>
 * </ol>
 */
@Service
public class IdempotencyService {

    public static final int MAX_KEY_LENGTH = 80;
    private static final Pattern VALID_KEY = Pattern.compile("[\\x21-\\x7E]{1," + MAX_KEY_LENGTH + "}");

    private final IdempotencyRepository records;
    private final Clock clock;

    public IdempotencyService(IdempotencyRepository records, Clock clock) {
        this.records = records;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<UUID> findPreviousResult(String key, String fingerprint) {
        requireValidKey(key);
        return records.findById(key).map(previous -> {
            if (!previous.requestFingerprint().equals(fingerprint)) {
                throw new IdempotencyKeyReusedException(key);
            }
            return previous.transferId();
        });
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void remember(String key, String fingerprint, UUID transferId) {
        requireValidKey(key);
        records.saveAndFlush(new IdempotencyRecord(key, fingerprint, transferId, clock.instant()));
    }

    private static void requireValidKey(String key) {
        if (key == null || !VALID_KEY.matcher(key).matches()) {
            throw new IllegalArgumentException(
                    "Idempotency-Key must be 1-" + MAX_KEY_LENGTH + " printable ASCII characters without spaces");
        }
    }
}
