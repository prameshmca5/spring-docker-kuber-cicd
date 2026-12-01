package com.example.transactionservice;

import com.example.platform.security.Caller;
import com.example.platform.security.CallerArgumentResolver;
import com.example.platform.web.BankingException;
import com.example.platform.web.PlatformExceptionHandler;
import com.example.transactionservice.api.LedgerController;
import com.example.transactionservice.api.TransactionController;
import com.example.transactionservice.application.LedgerService;
import com.example.transactionservice.application.LegacyMigration;
import com.example.transactionservice.domain.Direction;
import com.example.transactionservice.domain.Journal;
import com.example.transactionservice.domain.LedgerEntry;
import com.example.transactionservice.infrastructure.accounts.AccountClient;
import com.example.transactionservice.infrastructure.messaging.LedgerListener;
import com.example.transactionservice.infrastructure.messaging.PostingMessage;
import com.example.transactionservice.infrastructure.persistence.JournalRepository;
import com.example.transactionservice.infrastructure.persistence.LedgerEntryRepository;
import com.example.transactionservice.infrastructure.persistence.LegacyTransaction;
import com.example.transactionservice.infrastructure.persistence.LegacyTransactionRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LedgerTest {
    private final JournalRepository journals = mock(JournalRepository.class);
    private final LedgerEntryRepository entries = mock(LedgerEntryRepository.class);
    private final AccountClient accounts = mock(AccountClient.class);
    private final LedgerService ledger = new LedgerService(journals, entries, accounts);
    private static final BigDecimal TEN = new BigDecimal("10.00");

    private static PostingMessage transfer(String id, String debitAmount, String creditAmount) {
        return new PostingMessage(id, "TRANSFER", "Transfer CB1 → CB2", Instant.parse("2026-12-01T10:00:00Z"), List.of(
                new PostingMessage.Entry("CB1", 1L, "DEBIT", new BigDecimal(debitAmount)),
                new PostingMessage.Entry("CB2", 2L, "CREDIT", new BigDecimal(creditAmount))));
    }

    @Test
    void journalsMustBalance() {
        Journal j = Journal.post("T1", "TRANSFER", "d", null, List.of(
                new Journal.Line("CB1", 1L, Direction.DEBIT, TEN), new Journal.Line("CB2", 2L, Direction.CREDIT, TEN)));
        assertThat(j.getEntries()).hasSize(2);
        assertThat(j.getEntries().get(0).signedAmount()).isEqualByComparingTo("-10");
        assertThat(j.getEntries().get(1).signedAmount()).isEqualByComparingTo("10");
        assertThat(j.getEntries().get(1).getJournal()).isSameAs(j);
        assertThat(j.getOccurredAt()).isNotNull();
        assertThat(j.getPostedAt()).isNotNull();
        assertThat(Journal.post("T2", "X", "x".repeat(300), Instant.EPOCH, List.of(
                new Journal.Line("A", null, Direction.DEBIT, TEN), new Journal.Line("B", null, Direction.CREDIT, TEN))).getDescription()).hasSize(250);

        assertThatThrownBy(() -> Journal.post("T", "X", null, null, List.of(
                new Journal.Line("A", 1L, Direction.DEBIT, TEN), new Journal.Line("B", 2L, Direction.CREDIT, BigDecimal.ONE))))
                .hasMessageContaining("unbalanced");
        assertThatThrownBy(() -> Journal.post("T", "X", null, null, List.of(new Journal.Line("A", 1L, Direction.DEBIT, TEN))))
                .hasMessageContaining("at least two");
        assertThatThrownBy(() -> Journal.post(" ", "X", null, null, List.of())).hasMessageContaining("id is required");
        assertThatThrownBy(() -> Journal.post("T", "X", null, null, List.of(
                new Journal.Line("A", 1L, Direction.DEBIT, BigDecimal.ZERO), new Journal.Line("B", 2L, Direction.CREDIT, BigDecimal.ZERO))))
                .hasMessageContaining("invalid entry");
    }

    @Test
    void postingIsIdempotentAndValidated() {
        when(journals.existsByJournalId("T1")).thenReturn(false, true);
        assertThat(ledger.post(transfer("T1", "10", "10"))).isTrue();
        ArgumentCaptor<Journal> saved = ArgumentCaptor.forClass(Journal.class);
        verify(journals).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getJournalId()).isEqualTo("T1");
        assertThat(saved.getValue().getType()).isEqualTo("TRANSFER");
        assertThat(ledger.post(transfer("T1", "10", "10"))).isFalse();             // redelivered

        assertThatThrownBy(() -> ledger.post(transfer("T2", "10", "9"))).isInstanceOf(IllegalArgumentException.class);
        when(journals.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("dup"));
        assertThat(ledger.post(transfer("T3", "10", "10"))).isFalse();             // posted concurrently
        assertThatThrownBy(() -> ledger.post(new PostingMessage("T4", "X", null, null, null))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void listenerSkipsInvalidJournals() {
        LedgerService mocked = mock(LedgerService.class);
        when(mocked.post(any())).thenThrow(new IllegalArgumentException("unbalanced"));
        new LedgerListener(mocked).onPosting(transfer("T", "1", "2"));        // no exception: logged and skipped
        verify(mocked).post(any());
    }

    @Test
    void reconciliationComparesBalancesWithTheLedger() {
        Journal j = Journal.post("T1", "TRANSFER", "d", null, List.of(
                new Journal.Line("CB1", 1L, Direction.DEBIT, TEN), new Journal.Line("CB2", 2L, Direction.CREDIT, TEN)));
        when(entries.findAll()).thenReturn(j.getEntries());
        when(entries.balances()).thenReturn(List.of(balance(1L, "-10"), balance(2L, "10")));
        when(accounts.balances()).thenReturn(List.of(
                new AccountClient.Balance(1L, "CB1", 7L, new BigDecimal("-10")),
                new AccountClient.Balance(2L, "CB2", 8L, new BigDecimal("15")),
                new AccountClient.Balance(3L, "CB3", 8L, null)));

        LedgerService.Reconciliation r = ledger.reconcile();
        assertThat(r.accounts()).isEqualTo(3);
        assertThat(r.ledgerBalanced()).isTrue();
        assertThat(r.totalDebits()).isEqualByComparingTo("10");
        assertThat(r.mismatches()).hasSize(1);
        assertThat(r.mismatches().get(0).accountNumber()).isEqualTo("CB2");
        assertThat(r.mismatches().get(0).difference()).isEqualByComparingTo("5");
        assertThat(r.ok()).isFalse();
        ledger.scheduledReconciliation();                                         // logs ERROR, doesn't throw

        when(accounts.balances()).thenReturn(List.of(new AccountClient.Balance(1L, "CB1", 7L, new BigDecimal("-10"))));
        assertThat(ledger.reconcile().ok()).isTrue();
        ledger.scheduledReconciliation();
        when(accounts.balances()).thenThrow(new IllegalStateException("account-service down"));
        ledger.scheduledReconciliation();                                         // skipped, no exception
    }

    private static LedgerEntryRepository.AccountBalance balance(Long id, String b) {
        return new LedgerEntryRepository.AccountBalance() {
            public Long getAccountId() { return id; }
            public BigDecimal getBalance() { return new BigDecimal(b); }
        };
    }

    @Test
    void legacyRowsBecomeBalancedJournalsOnce() {
        LegacyTransactionRepository legacy = mock(LegacyTransactionRepository.class);
        LegacyTransaction credit = new LegacyTransaction(1L, 100.0, "CREDIT", "Opening deposit", LocalDateTime.of(2026, 11, 30, 9, 0));
        LegacyTransaction debit = new LegacyTransaction(1L, 25.5, "DEBIT", "Transfer to CB2", null);
        LegacyTransaction junk = new LegacyTransaction(null, 0.0, "DEBIT", null, null);
        when(legacy.notMigrated()).thenReturn(List.of(credit, debit, junk));
        new LegacyMigration(legacy, journals).run(null);

        ArgumentCaptor<Journal> saved = ArgumentCaptor.forClass(Journal.class);
        verify(journals, times(2)).save(saved.capture());
        Journal first = saved.getAllValues().get(0);
        assertThat(first.getType()).isEqualTo("MIGRATED");
        assertThat(first.getEntries()).extracting(LedgerEntry::getDirection).containsExactly(Direction.CREDIT, Direction.DEBIT);
        assertThat(first.getEntries().get(1).getAccount()).isEqualTo("EXTERNAL:MIGRATION");
        assertThat(saved.getAllValues().get(1).getEntries().get(0).getAmount()).isEqualByComparingTo("25.50");
        assertThat(credit.isMigrated() && debit.isMigrated() && junk.isMigrated()).isTrue();
        assertThat(credit.getDescription()).isEqualTo("Opening deposit");
        assertThat(credit.getType()).isEqualTo("CREDIT");
        assertThat(credit.getTimestamp()).isNotNull();
        assertThat(credit.getId()).isNull();

        when(legacy.notMigrated()).thenReturn(List.of());
        new LegacyMigration(legacy, journals).run(null);
        verify(journals, times(2)).save(any());
    }

    @Test
    void historyIsOnlyForTheCallersAccounts() throws Exception {
        Journal j = Journal.post("TRF-1", "TRANSFER", "Transfer CB1 → CB2 - Rent", Instant.parse("2026-12-01T10:00:00Z"), List.of(
                new Journal.Line("CB1", 1L, Direction.DEBIT, TEN), new Journal.Line("CB2", 2L, Direction.CREDIT, TEN)));
        when(accounts.accountsOf(7L)).thenReturn(List.of(new AccountClient.AccountRef(1L, "CB1")));
        when(accounts.accountsOf(9L)).thenReturn(List.of());
        when(entries.history(Set.of(1L))).thenReturn(List.of(j.getEntries().get(0)));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new TransactionController(ledger), new LedgerController(ledger))
                .setControllerAdvice(new PlatformExceptionHandler()).setCustomArgumentResolvers(new CallerArgumentResolver()).build();

        mvc.perform(get("/api/v1/transactions").header("X-User-Id", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].accountId").value(1))
                .andExpect(jsonPath("$[0].type").value("DEBIT"))
                .andExpect(jsonPath("$[0].amount").value(10.0))
                .andExpect(jsonPath("$[0].description").value("Transfer CB1 → CB2 - Rent"))
                .andExpect(jsonPath("$[0].journalId").value("TRF-1"))
                .andExpect(jsonPath("$[0].journalType").value("TRANSFER"));
        mvc.perform(get("/api/v1/transactions").header("X-User-Id", "7").param("accountId", "1")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/transactions").header("X-User-Id", "7").param("accountId", "1,2"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value("You can only see your own accounts"));
        mvc.perform(get("/api/v1/transactions").header("X-User-Id", "9")).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/transactions")).andExpect(status().isUnauthorized());

        when(entries.balances()).thenReturn(List.of());
        when(entries.findAll()).thenReturn(List.of());
        when(accounts.balances()).thenReturn(List.of());
        mvc.perform(get("/api/v1/ledger/reconciliation")).andExpect(jsonPath("$.ledgerBalanced").value(true))
                .andExpect(jsonPath("$.ok").value(true));
        assertThat(new Caller(7L, null).is(7L)).isTrue();
        assertThatThrownBy(() -> ledger.history(new Caller(7L, null), List.of(5L))).isInstanceOf(BankingException.Forbidden.class);
    }
}
