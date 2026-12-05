package com.example.accountservice.api;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** Body of POST /api/v1/accounts/transfer. */
public record TransferRequest(
        @NotNull(message = "fromAccountId is required") Long fromAccountId,
        @NotBlank(message = "toAccountNumber is required") String toAccountNumber,
        @NotNull(message = "amount is required") @Positive(message = "amount must be greater than 0")
        @Digits(integer = 13, fraction = 2, message = "amount has at most 2 decimals") BigDecimal amount,
        @Size(max = 140, message = "description must be at most 140 characters") String description) {
}
