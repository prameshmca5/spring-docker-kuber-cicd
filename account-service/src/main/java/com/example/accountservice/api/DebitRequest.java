package com.example.accountservice.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Internal debit for a scheduled bill payment; reference makes it idempotent. */
public record DebitRequest(
        @NotBlank(message = "reference is required") @Size(max = 64) String reference,
        @NotNull(message = "customerId is required") Long customerId,
        @NotNull(message = "amount is required") @Positive(message = "amount must be greater than 0") BigDecimal amount,
        @Size(max = 200) String description) {
}
