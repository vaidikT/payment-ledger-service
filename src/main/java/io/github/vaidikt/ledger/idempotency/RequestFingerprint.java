package io.github.vaidikt.ledger.idempotency;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * SHA-256 fingerprint of a write request.
 * <p>
 * Stored next to the Idempotency-Key, it lets the service tell a genuine retry
 * (same key, same request) from a client bug (same key, different request).
 */
public final class RequestFingerprint {

    private RequestFingerprint() {
    }

    /**
     * Fingerprints an operation name and its parameters. Amounts are normalised first,
     * so {@code 10} and {@code 10.00} produce the same fingerprint.
     */
    public static String of(String operation, Object... parts) {
        String canonical = Stream.concat(Stream.of(operation), Stream.of(parts))
                .map(RequestFingerprint::canonical)
                .collect(Collectors.joining("|"));
        return sha256Hex(canonical);
    }

    private static String canonical(Object part) {
        if (part instanceof BigDecimal amount) {
            return amount.stripTrailingZeros().toPlainString();
        }
        return Objects.toString(part, "");
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is always available in the JDK", ex);
        }
    }
}
