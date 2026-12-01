package com.example.accountservice.api;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

/** Body of POST /api/v1/accounts. The owner is always the caller, never taken from the body. */
public record OpenAccountRequest(
        @NotBlank(message = "accountType is required")
        @Pattern(regexp = "SAVINGS|CURRENT|SALARY", message = "accountType must be SAVINGS, CURRENT or SALARY")
        String accountType,
        @PositiveOrZero(message = "initialDeposit must not be negative")
        @Digits(integer = 13, fraction = 2, message = "initialDeposit has at most 2 decimals")
        BigDecimal initialDeposit) {
}
