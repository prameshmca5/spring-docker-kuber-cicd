package com.example.platform.event;

import java.math.BigDecimal;

/** Payloads for account-service domain events. */
public final class AccountEvents {

    public record AccountOpened(
            Long accountId, String accountNumber, String accountType, Long customerId) {}

    public record MoneyDebited(
            Long accountId, String accountNumber, BigDecimal amount,
            String reference, String kind, Long customerId) {}

    public record MoneyCredited(
            Long accountId, String accountNumber, BigDecimal amount,
            String reference, String kind, Long customerId) {}

    public record TransferCompleted(
            String reference, Long fromAccountId, Long toAccountId,
            BigDecimal amount, String description) {}

    private AccountEvents() {}
}
