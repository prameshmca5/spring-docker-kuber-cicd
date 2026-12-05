package com.example.transactionservice.application;

import com.example.platform.security.Caller;
import com.example.platform.web.BankingException;
import com.example.transactionservice.domain.Direction;
import com.example.transactionservice.domain.Journal;
import com.example.transactionservice.domain.LedgerEntry;
import com.example.transactionservice.infrastructure.accounts.AccountClient;
import com.example.transactionservice.infrastructure.messaging.PostingMessage;
import com.example.transactionservice.infrastructure.persistence.JournalRepository;
import com.example.transactionservice.infrastructure.persistence.LedgerEntryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/** The double-entry ledger: posting journals, customer history, reconciliation. */
@Service
public class LedgerService {
    private static final Logger log = LoggerFactory.getLogger(LedgerService.class);
    private final JournalRepository journals;
    private final LedgerEntryRepository entries;
    private final AccountClient accounts;

    public LedgerService(JournalRepository journals, LedgerEntryRepository entries, AccountClient accounts) {
        this.journals = journals;
        this.entries = entries;
        this.accounts = accounts;
    }

    /** Posts a journal once; a redelivered journal is ignored. Unbalanced: IllegalArgumentException. */
    @Transactional
    public boolean post(PostingMessage m) {
        if (journals.existsByJournalId(m.journalId())) {
            log.info("Journal {} already posted, ignored", m.journalId());
            return false;
        }
        List<Journal.Line> lines = m.entries() == null ? List.of() : m.entries().stream()
                .map(e -> new Journal.Line(e.account(), e.accountId(), e.direction() == null ? null : Direction.valueOf(e.direction()), e.amount()))
                .toList();
        try {
            journals.saveAndFlush(Journal.post(m.journalId(), m.type(), m.description(), m.occurredAt(), lines));
        } catch (DataIntegrityViolationException raced) {
            log.info("Journal {} posted concurrently, ignored", m.journalId());
            return false;
        }
        log.info("Posted {} journal {} ({} entries)", m.type(), m.journalId(), lines.size());
        return true;
    }

    /** Entries of the caller's accounts (all, or the given ones), newest first. */
    @Transactional(readOnly = true)
    public List<LedgerEntry> history(Caller caller, List<Long> accountIds) {
        Set<Long> owned = accounts.accountsOf(caller.id()).stream().map(AccountClient.AccountRef::id).collect(Collectors.toSet());
        Set<Long> wanted = accountIds == null || accountIds.isEmpty() ? owned : new HashSet<>(accountIds);
        if (!owned.containsAll(wanted)) {
            throw new BankingException.Forbidden("You can only see your own accounts");
        }
        return wanted.isEmpty() ? List.of() : entries.history(wanted);
    }

    /** One account whose balance and ledger disagree. */
    public record Mismatch(Long accountId, String accountNumber, BigDecimal accountBalance, BigDecimal ledgerBalance, BigDecimal difference) {
    }

    public record Reconciliation(Instant checkedAt, int accounts, boolean ledgerBalanced, BigDecimal totalDebits,
                                 BigDecimal totalCredits, List<Mismatch> mismatches) {
        @com.fasterxml.jackson.annotation.JsonProperty("ok")
        public boolean ok() {
            return ledgerBalanced && mismatches.isEmpty();
        }
    }

    /**
     * Every account's balance (account-service) against the ledger (credits
     * minus debits), plus the ledger's own invariant: all debits = all credits.
     */
    @Transactional(readOnly = true)
    public Reconciliation reconcile() {
        Map<Long, BigDecimal> ledger = new HashMap<>();
        entries.balances().forEach(b -> ledger.put(b.getAccountId(), b.getBalance()));
        List<AccountClient.Balance> balances = accounts.balances();
        List<Mismatch> mismatches = new ArrayList<>();
        for (AccountClient.Balance b : balances) {
            BigDecimal actual = b.balance() == null ? BigDecimal.ZERO : b.balance();
            BigDecimal booked = ledger.getOrDefault(b.id(), BigDecimal.ZERO);
            if (actual.compareTo(booked) != 0) {
                mismatches.add(new Mismatch(b.id(), b.accountNumber(), actual, booked, actual.subtract(booked)));
            }
        }
        BigDecimal debits = BigDecimal.ZERO;
        BigDecimal credits = BigDecimal.ZERO;
        for (LedgerEntry e : entries.findAll()) {
            if (e.getDirection() == Direction.DEBIT) {
                debits = debits.add(e.getAmount());
            } else {
                credits = credits.add(e.getAmount());
            }
        }
        return new Reconciliation(Instant.now(), balances.size(), debits.compareTo(credits) == 0, debits, credits, mismatches);
    }

    /** Hourly check; differences are logged as ERROR, so ELK and the log check show them. */
    @Scheduled(initialDelayString = "PT2M", fixedDelayString = "PT1H")
    @Transactional(readOnly = true)   // reconcile() is called directly (no proxy), so the transaction starts here
    public void scheduledReconciliation() {
        try {
            Reconciliation r = reconcile();
            if (r.ok()) {
                log.info("Reconciliation OK: {} accounts match the ledger", r.accounts());
            } else {
                log.error("Reconciliation FAILED: ledger balanced={}, {} account(s) differ: {}", r.ledgerBalanced(),
                        r.mismatches().size(), r.mismatches());
            }
        } catch (RuntimeException e) {
            log.warn("Reconciliation skipped: {}", e.toString());
        }
    }
}
