package com.example.accountservice;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;

/** Body of POST /api/v1/accounts. Number, id and timestamps are generated. */
public record OpenAccountRequest(
        @NotNull(message = "customerId is required") Long customerId,
        @NotBlank(message = "accountType is required")
        @Pattern(regexp = "SAVINGS|CURRENT|SALARY", message = "accountType must be SAVINGS, CURRENT or SALARY")
        String accountType,
        @PositiveOrZero(message = "initialDeposit must not be negative") Double initialDeposit) {
}
