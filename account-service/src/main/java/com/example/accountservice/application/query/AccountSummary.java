package com.example.accountservice.application.query;

import com.example.accountservice.domain.Account;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Read model — a denormalised, presentation-ready view of an account.
 * Returned by queries; never used for writes. Keeps domain logic out of
 * the API layer.
 */
public record AccountSummary(
        Long          id,
        String        accountNumber,
        String        accountType,
        String        accountTypeLabel,
        BigDecimal    balance,
        String        status,
        LocalDateTime openedAt,
        Long          customerId) {

    public static AccountSummary from(Account a) {
        String type = a.getAccountType();
        return new AccountSummary(
                a.getId(),
                a.getAccountNumber(),
                type,
                label(type),
                a.getBalance(),
                a.getBalance().signum() >= 0 ? "ACTIVE" : "OVERDRAWN",
                a.getCreatedAt(),
                a.getCustomerId());
    }

    private static String label(String type) {
        return switch (type) {
            case "SAVINGS" -> "Savings Account";
            case "SALARY"  -> "Salary Account";
            case "CURRENT" -> "Current Account";
            default        -> type;
        };
    }
}
