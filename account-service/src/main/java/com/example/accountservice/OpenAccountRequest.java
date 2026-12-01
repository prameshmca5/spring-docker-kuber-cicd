package com.example.accountservice;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * Body of POST /api/v1/accounts. The owner is always the caller (X-User-Id
 * from the gateway), never taken from the body; number, id and timestamps
 * are generated.
 */
public record OpenAccountRequest(
        @NotBlank(message = "accountType is required")
        @Pattern(regexp = "SAVINGS|CURRENT|SALARY", message = "accountType must be SAVINGS, CURRENT or SALARY")
        String accountType,
        @PositiveOrZero(message = "initialDeposit must not be negative") Double initialDeposit) {
}
