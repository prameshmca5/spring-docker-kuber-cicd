package com.example.accountservice;

/** One history entry sent to transaction-service (POST /api/v1/transactions). */
public record TransactionRecord(Long accountId, Double amount, String type, String description) {
}
