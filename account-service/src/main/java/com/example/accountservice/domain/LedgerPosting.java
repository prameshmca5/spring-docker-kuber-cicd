package com.example.accountservice.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * A balanced double-entry journal sent to the ledger (transaction-service,
 * topic ledger.postings). Customer accounts are liabilities of the bank, so a
 * DEBIT lowers and a CREDIT raises a customer's balance. External sides use
 * account codes EXTERNAL:CASH (deposits) and EXTERNAL:BILLERS (bill payments).
 */
public record LedgerPosting(String journalId, String type, String description, Instant occurredAt, List<Entry> entries) {
    public static final String CASH = "EXTERNAL:CASH";
    public static final String BILLERS = "EXTERNAL:BILLERS";

    public record Entry(String account, Long accountId, String direction, BigDecimal amount) {
        public static Entry debit(Account a, BigDecimal amount) { return new Entry(a.getAccountNumber(), a.getId(), "DEBIT", amount); }
        public static Entry credit(Account a, BigDecimal amount) { return new Entry(a.getAccountNumber(), a.getId(), "CREDIT", amount); }
        public static Entry debitExternal(String code, BigDecimal amount) { return new Entry(code, null, "DEBIT", amount); }
        public static Entry creditExternal(String code, BigDecimal amount) { return new Entry(code, null, "CREDIT", amount); }
    }

    public static LedgerPosting transfer(String reference, Account from, Account to, BigDecimal amount, String description) {
        return new LedgerPosting(reference, "TRANSFER", description, Instant.now(),
                List.of(Entry.debit(from, amount), Entry.credit(to, amount)));
    }

    public static LedgerPosting deposit(String reference, Account to, BigDecimal amount, String description) {
        return new LedgerPosting(reference, "DEPOSIT", description, Instant.now(),
                List.of(Entry.debitExternal(CASH, amount), Entry.credit(to, amount)));
    }

    /** Compensation of a bill payment: the reverse journal (billers pay the customer back). */
    public static LedgerPosting refund(String reference, Account to, BigDecimal amount, String description) {
        return new LedgerPosting(reference, "REFUND", description, Instant.now(),
                List.of(Entry.debitExternal(BILLERS, amount), Entry.credit(to, amount)));
    }

    public static LedgerPosting billPayment(String reference, Account from, BigDecimal amount, String description) {
        return new LedgerPosting(reference, "BILL_PAYMENT", description, Instant.now(),
                List.of(Entry.debit(from, amount), Entry.creditExternal(BILLERS, amount)));
    }
}
