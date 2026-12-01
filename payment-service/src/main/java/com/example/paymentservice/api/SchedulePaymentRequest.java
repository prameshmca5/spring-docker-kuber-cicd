package com.example.paymentservice.api;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Body of POST /api/v1/payments. The owner is the caller; id, status and
 * timestamps are never taken from the body. dueDate defaults to today.
 */
public record SchedulePaymentRequest(
        @NotNull(message = "accountId is required") Long accountId,
        @NotNull(message = "amount is required") @Positive(message = "amount must be greater than 0")
        @Digits(integer = 13, fraction = 2, message = "amount has at most 2 decimals") BigDecimal amount,
        @Size(max = 40) String billerId,
        @Size(max = 80) String billerName,
        LocalDate dueDate) {
}
