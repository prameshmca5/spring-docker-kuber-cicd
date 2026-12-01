package com.example.transactionservice.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A double-entry journal: two or more entries whose debits equal their
 * credits. Built only through {@link #post}, which enforces that, so an
 * unbalanced journal can never be stored. journalId (the movement's
 * reference) is unique: a journal is posted once even if delivered twice.
 */
@Entity
@Table(name = "ledger_journal")
public class Journal {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 64)
    private String journalId;
    @Column(nullable = false, length = 30)
    private String type;
    @Column(length = 250)
    private String description;
    @Column(nullable = false)
    private Instant occurredAt;
    @Column(nullable = false)
    private Instant postedAt = Instant.now();
    @OneToMany(mappedBy = "journal", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<LedgerEntry> entries = new ArrayList<>();

    protected Journal() {
    }

    /** One line of a journal to post. */
    public record Line(String account, Long accountId, Direction direction, BigDecimal amount) {
    }

    public static Journal post(String journalId, String type, String description, Instant occurredAt, List<Line> lines) {
        if (journalId == null || journalId.isBlank()) {
            throw new IllegalArgumentException("Journal id is required");
        }
        if (lines == null || lines.size() < 2) {
            throw new IllegalArgumentException("Journal " + journalId + " needs at least two entries");
        }
        BigDecimal debits = BigDecimal.ZERO;
        BigDecimal credits = BigDecimal.ZERO;
        for (Line l : lines) {
            if (l.amount() == null || l.amount().signum() <= 0 || l.direction() == null || l.account() == null) {
                throw new IllegalArgumentException("Journal " + journalId + " has an invalid entry: " + l);
            }
            if (l.direction() == Direction.DEBIT) {
                debits = debits.add(l.amount());
            } else {
                credits = credits.add(l.amount());
            }
        }
        if (debits.compareTo(credits) != 0) {
            throw new IllegalArgumentException("Journal " + journalId + " is unbalanced: debits " + debits + " ≠ credits " + credits);
        }
        Journal j = new Journal();
        j.journalId = journalId;
        j.type = type;
        j.description = description == null ? null : description.substring(0, Math.min(250, description.length()));
        j.occurredAt = occurredAt == null ? Instant.now() : occurredAt;
        for (Line l : lines) {
            j.entries.add(new LedgerEntry(j, l.account(), l.accountId(), l.direction(), l.amount()));
        }
        return j;
    }

    public Long getId() { return id; }
    public String getJournalId() { return journalId; }
    public String getType() { return type; }
    public String getDescription() { return description; }
    public Instant getOccurredAt() { return occurredAt; }
    public Instant getPostedAt() { return postedAt; }
    public List<LedgerEntry> getEntries() { return Collections.unmodifiableList(entries); }
}
