package com.example.accountservice.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Internal: compensate a bill payment (saga step). reference makes it idempotent. */
public record RefundRequest(
        @NotBlank @Size(max = 64) String reference,
        @NotBlank @Size(max = 64) String originalReference,
        @NotNull Long customerId,
        @NotNull @Positive BigDecimal amount,
        @Size(max = 200) String description) {
}
