package io.github.vaidikt.ledger.transfer.web;

import java.math.BigDecimal;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Request bodies for the transfer endpoints. */
public final class TransferRequests {

    private TransferRequests() {
    }

    public record DepositRequest(
            @NotNull UUID accountId,
            @Schema(example = "2500.00") @NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal amount,
            @Schema(example = "INR") @NotBlank @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO 4217 code")
            String currency,
            @Schema(example = "Salary December") @Size(max = 140) String reference
    ) {
    }

    public record TransferRequest(
            @NotNull UUID sourceAccountId,
            @NotNull UUID destinationAccountId,
            @Schema(example = "499.99") @NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal amount,
            @Schema(example = "INR") @NotBlank @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO 4217 code")
            String currency,
            @Schema(example = "Dinner split") @Size(max = 140) String reference
    ) {
    }

    public record ReversalRequest(
            @Schema(example = "Customer dispute #1042") @Size(max = 140) String reason
    ) {
    }
}
