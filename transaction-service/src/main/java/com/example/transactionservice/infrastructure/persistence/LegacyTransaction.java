package com.example.transactionservice.infrastructure.persistence;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Rows of the pre-ledger history (table bank_transactions). Migrated once
 * into balanced journals by LegacyMigration; kept, flagged, for audit.
 */
@Entity
@Table(name = "bank_transactions")
public class LegacyTransaction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    private Double amount;
    private String type;
    private String description;
    private LocalDateTime timestamp;
    private Boolean migrated;

    protected LegacyTransaction() {
    }

    public LegacyTransaction(Long accountId, Double amount, String type, String description, LocalDateTime timestamp) {
        this.accountId = accountId;
        this.amount = amount;
        this.type = type;
        this.description = description;
        this.timestamp = timestamp;
    }

    public Long getId() { return id; }
    public Long getAccountId() { return accountId; }
    public Double getAmount() { return amount; }
    public String getType() { return type; }
    public String getDescription() { return description; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public boolean isMigrated() { return Boolean.TRUE.equals(migrated); }

    public void markMigrated() { this.migrated = true; }
}
