package com.example.transactionservice.infrastructure.messaging;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** A journal as account-service publishes it on topic ledger.postings. */
public record PostingMessage(String journalId, String type, String description, Instant occurredAt, List<Entry> entries) {
    public record Entry(String account, Long accountId, String direction, BigDecimal amount) {
    }
}
