package com.example.transactionservice.api;

import com.example.transactionservice.domain.LedgerEntry;

import java.math.BigDecimal;
import java.time.Instant;

/** History line as the website expects it (same shape as before the ledger), plus the journal. */
public record TransactionView(Long id, Long accountId, BigDecimal amount, String type, String description,
                              Instant timestamp, String journalId, String journalType) {
    static TransactionView of(LedgerEntry e) {
        return new TransactionView(e.getId(), e.getAccountId(), e.getAmount(), e.getDirection().name(),
                e.getJournal().getDescription(), e.getOccurredAt(), e.getJournal().getJournalId(), e.getJournal().getType());
    }
}
