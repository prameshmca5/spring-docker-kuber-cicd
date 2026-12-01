package com.example.transactionservice.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

/** One side of a journal: an amount debited or credited to one ledger account. */
@Entity
@Table(name = "ledger_entry", indexes = @Index(name = "ix_entry_account", columnList = "accountId,occurredAt"))
public class LedgerEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "journal_id")
    private Journal journal;
    /** Account number, or an external code such as EXTERNAL:CASH. */
    @Column(nullable = false, length = 40)
    private String account;
    /** Customer account id; null for external accounts. */
    private Long accountId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 6)
    private Direction direction;
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;
    @Column(nullable = false)
    private Instant occurredAt;

    protected LedgerEntry() {
    }

    LedgerEntry(Journal journal, String account, Long accountId, Direction direction, BigDecimal amount) {
        this.journal = journal;
        this.account = account;
        this.accountId = accountId;
        this.direction = direction;
        this.amount = amount;
        this.occurredAt = journal.getOccurredAt();
    }

    /** Effect on the account's balance: +amount for a credit, -amount for a debit. */
    public BigDecimal signedAmount() {
        return direction == Direction.CREDIT ? amount : amount.negate();
    }

    public Long getId() { return id; }
    public Journal getJournal() { return journal; }
    public String getAccount() { return account; }
    public Long getAccountId() { return accountId; }
    public Direction getDirection() { return direction; }
    public BigDecimal getAmount() { return amount; }
    public Instant getOccurredAt() { return occurredAt; }
}
