package io.github.vaidikt.ledger.account.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record OpenAccountRequest(

        @Schema(example = "Asha Mehta")
        @NotBlank
        @Size(max = 120)
        String ownerName,

        @Schema(example = "INR", description = "ISO 4217 currency code")
        @NotBlank
        @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO 4217 code, e.g. INR")
        String currency
) {
}
