package com.example.accountservice.application;

import com.example.accountservice.domain.Account;
import com.example.accountservice.domain.AccountType;
import com.example.accountservice.domain.LedgerPosting;
import com.example.accountservice.domain.Movement;
import com.example.accountservice.infrastructure.messaging.Events;
import com.example.accountservice.infrastructure.messaging.NotificationEvent;
import com.example.platform.event.AccountEvents;
import com.example.platform.event.DomainEvent;
import com.example.accountservice.infrastructure.persistence.AccountRepository;
import com.example.accountservice.infrastructure.persistence.MovementRepository;
import com.example.platform.outbox.Outbox;
import com.example.platform.security.Caller;
import com.example.platform.web.BankingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ApplicationTest {
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final MovementRepository movements = mock(MovementRepository.class);
    private final Outbox outbox = mock(Outbox.class);
    private final Events events = new Events(outbox);
    private final MoneyMovement money = new MoneyMovement(accounts, movements, events);
    private final Caller alice = new Caller(7L, "ROLE_USER");

    private Account a1, b2;

    static Account account(long id, long customer, String number, String balance, AccountType type) {
        Account a = new Account(customer, type, number);
        ReflectionTestUtils.setField(a, "id", id);
        if (new BigDecimal(balance).signum() > 0) a.credit(new BigDecimal(balance));
        return a;
    }

    @BeforeEach
    void setUp() {
        a1 = account(1, 7, "CB0000000001", "5000", AccountType.SAVINGS);
        b2 = account(2, 8, "CB0000000002", "100", AccountType.CURRENT);
        when(accounts.findById(1L)).thenReturn(Optional.of(a1));
        when(accounts.findById(2L)).thenReturn(Optional.of(b2));
        when(accounts.findByAccountNumber("CB0000000002")).thenReturn(Optional.of(b2));
        when(accounts.findByAccountNumber("CB0000000001")).thenReturn(Optional.of(a1));
        when(movements.save(any(Movement.class))).thenAnswer(i -> i.getArgument(0));
        when(movements.sentSince(anyLong(), any())).thenReturn(BigDecimal.ZERO);
        when(movements.recentAmounts(anyLong(), any())).thenReturn(List.of());
        when(movements.hasPaid(anyLong(), anyLong())).thenReturn(true);
    }

    @Test
    void transferMovesMoneyAndPublishesLedgerAndNotifications() {
        MoneyMovement.Outcome out = new TransferService(money).transfer(alice, 1L, " CB0000000002 ", new BigDecimal("2500"), " Rent ");

        assertThat(out.blocked()).isFalse();
        assertThat(a1.getBalance()).isEqualByComparingTo("2500");
        assertThat(b2.getBalance()).isEqualByComparingTo("2600");
        assertThat(out.movement().getDescription()).isEqualTo("Rent");
        ArgumentCaptor<Object> payloads = ArgumentCaptor.forClass(Object.class);
        verify(outbox).publish(eq(Events.LEDGER), startsWith("TRF-"), payloads.capture());
        LedgerPosting posting = (LedgerPosting) payloads.getValue();
        assertThat(posting.description()).isEqualTo("Transfer CB0000000001 → CB0000000002 - Rent");
        assertThat(posting.entries()).extracting(LedgerPosting.Entry::direction).containsExactly("DEBIT", "CREDIT");
        verify(outbox).publish(Events.TRANSACTION_CREATED, "7", new NotificationEvent(7L, "TRANSFER_SENT", "2500.00 sent to CB0000000002"));
        verify(outbox).publish(Events.TRANSACTION_CREATED, "8", new NotificationEvent(8L, "TRANSFER_RECEIVED", "2500.00 received from CB0000000001"));
    }

    @Test
    void ownTransfersNotifyOnceAndAveragesAreComputed() {
        Account a3 = account(3, 7, "CB0000000003", "0", AccountType.SALARY);
        when(accounts.findByAccountNumber("CB0000000003")).thenReturn(Optional.of(a3));
        when(movements.recentAmounts(eq(1L), any())).thenReturn(List.of(new BigDecimal("100"), new BigDecimal("300")));
        money.transfer(7L, 1L, "CB0000000003", new BigDecimal("10"), null);
        verify(outbox, times(1)).publish(eq(Events.TRANSACTION_CREATED), anyString(), any());
    }

    @Test
    void blockedTransfersAreRecordedNotifiedAndReported() {
        when(movements.hasPaid(7L, 2L)).thenReturn(false);
        Throwable t = catchThrowableOf(() -> new TransferService(money).transfer(alice, 1L, "CB0000000002", new BigDecimal("60000"), null));

        assertThat(t).isInstanceOf(BankingException.RuleViolation.class).hasMessage("Transfer blocked");
        assertThat(((BankingException) t).details()).contains("A first transfer to a new payee is limited to ₹50,000");
        assertThat(a1.getBalance()).isEqualByComparingTo("5000");
        ArgumentCaptor<Movement> saved = ArgumentCaptor.forClass(Movement.class);
        verify(movements).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(Movement.Status.BLOCKED);
        verify(outbox).publish(eq(Events.TRANSACTION_CREATED), eq("7"), argThat(p -> ((NotificationEvent) p).eventType().equals("TRANSFER_BLOCKED")));
        verify(outbox, never()).publish(eq(Events.LEDGER), anyString(), any());
    }

    private static Throwable catchThrowableOf(Runnable r) {
        try { r.run(); return null; } catch (Throwable t) { return t; }
    }

    @Test
    void transferRefusals() {
        assertThatThrownBy(() -> money.transfer(7L, 2L, "CB0000000001", BigDecimal.ONE, null))
                .isInstanceOf(BankingException.NotFound.class).hasMessage("Account 2 not found");          // not the caller's
        assertThatThrownBy(() -> money.transfer(7L, 1L, "CB9", BigDecimal.ONE, null))
                .isInstanceOf(BankingException.NotFound.class).hasMessage("No account with number CB9");
        assertThatThrownBy(() -> money.transfer(7L, 1L, "CB0000000001", BigDecimal.ONE, null))
                .isInstanceOf(BankingException.RuleViolation.class);
        assertThatThrownBy(() -> money.transfer(7L, 1L, "CB0000000002", new BigDecimal("9000"), null))
                .isInstanceOf(BankingException.RuleViolation.class).hasMessage("Insufficient funds");
        verify(outbox, never()).publish(anyString(), anyString(), any());
    }

    @Test
    void optimisticConflictsAreRetriedThenReported() {
        MoneyMovement flaky = mock(MoneyMovement.class);
        Movement m = new Movement("R", Movement.Kind.BILL_PAYMENT, Movement.Status.COMPLETED, 7L, a1, null, "x", BigDecimal.ONE, "x", null);
        when(flaky.billPayment(7L, 1L, "R", BigDecimal.ONE, "x"))
                .thenThrow(new OptimisticLockingFailureException("race")).thenReturn(m);
        assertThat(new PaymentDebitService(flaky).debit(7L, 1L, "R", BigDecimal.ONE, "x")).isSameAs(m);

        when(flaky.transfer(anyLong(), anyLong(), anyString(), any(), any())).thenThrow(new OptimisticLockingFailureException("race"));
        assertThatThrownBy(() -> new TransferService(flaky).transfer(alice, 1L, "CB2", BigDecimal.ONE, null))
                .isInstanceOf(BankingException.Conflict.class);
        verify(flaky, times(Retry.ATTEMPTS)).transfer(anyLong(), anyLong(), anyString(), any(), any());
    }

    @Test
    void billPaymentsDebitOnceAndPostToBillers() {
        when(movements.findByReference("payment-9")).thenReturn(Optional.empty());
        Movement m = money.billPayment(7L, 1L, "payment-9", new BigDecimal("1200"), "Electricity");
        assertThat(m.getKind()).isEqualTo(Movement.Kind.BILL_PAYMENT);
        assertThat(a1.getBalance()).isEqualByComparingTo("3800");
        verify(outbox).publish(eq(Events.LEDGER), eq("payment-9"), argThat(p -> ((LedgerPosting) p).type().equals("BILL_PAYMENT")));

        when(movements.findByReference("payment-9")).thenReturn(Optional.of(m));
        assertThat(money.billPayment(7L, 1L, "payment-9", new BigDecimal("1200"), "Electricity")).isSameAs(m);
        assertThat(a1.getBalance()).isEqualByComparingTo("3800");                                   // not again
        assertThatThrownBy(() -> money.billPayment(8L, 1L, "payment-10", BigDecimal.ONE, "x")).isInstanceOf(BankingException.NotFound.class);
    }

    @Test
    void accountsAreOpenedListedAndProtected() {
        AccountService service = new AccountService(accounts, movements, events);
        when(accounts.existsByAccountNumber(anyString())).thenReturn(true, false);
        when(accounts.save(any(Account.class))).thenAnswer(i -> { Account a = i.getArgument(0); ReflectionTestUtils.setField(a, "id", 5L); return a; });

        Account opened = service.open(alice, AccountType.SAVINGS, new BigDecimal("1000"));
        assertThat(opened.getAccountNumber()).matches("CB\\d{10}");
        assertThat(opened.getBalance()).isEqualByComparingTo("1000");
        verify(outbox).publish(eq(Events.LEDGER), startsWith("DEP-"), argThat(p -> ((LedgerPosting) p).type().equals("DEPOSIT")));
        verify(outbox).publish(eq(Events.ACCOUNT_CREATED), eq("7"),
                argThat(p -> p instanceof DomainEvent<?> e && e.eventType().equals("account.opened")));

        Account empty = service.open(alice, AccountType.CURRENT, null);
        assertThat(empty.getBalance()).isEqualByComparingTo("0");
        service.open(alice, AccountType.SALARY, BigDecimal.ZERO);
        verify(outbox, times(1)).publish(eq(Events.LEDGER), anyString(), any());

        when(accounts.findByCustomerIdOrderByIdAsc(7L)).thenReturn(List.of(a1));
        assertThat(service.list(alice)).containsExactly(a1);
        assertThat(service.get(1L, alice)).isSameAs(a1);
        assertThatThrownBy(() -> service.get(2L, alice)).isInstanceOf(BankingException.NotFound.class);
        service.history(alice, 5000);
        service.history(alice, 0);
        verify(movements, times(2)).findByCustomerIdOrderByCreatedAtDescIdDesc(eq(7L), any());
    }

    @Test
    void refundsCompensateABillPaymentOnce() {
        Movement paid = new Movement("payment-9", Movement.Kind.BILL_PAYMENT, Movement.Status.COMPLETED, 7L, a1, null, "Gas",
                new BigDecimal("1200"), "Gas", null);
        when(movements.findByReference("refund-payment-9")).thenReturn(Optional.empty());
        when(movements.findByReference("payment-9")).thenReturn(Optional.of(paid));

        Movement r = new PaymentDebitService(money).refund(7L, 1L, "refund-payment-9", "payment-9", new BigDecimal("1200"), "Refund: Gas");
        assertThat(r.getKind()).isEqualTo(Movement.Kind.REFUND);
        assertThat(a1.getBalance()).isEqualByComparingTo("6200");
        verify(outbox).publish(eq(Events.LEDGER), eq("refund-payment-9"), argThat(p -> {
            LedgerPosting lp = (LedgerPosting) p;
            return lp.type().equals("REFUND") && lp.entries().get(0).account().equals(LedgerPosting.BILLERS);
        }));

        when(movements.findByReference("refund-payment-9")).thenReturn(Optional.of(r));
        assertThat(money.refund(7L, 1L, "refund-payment-9", "payment-9", new BigDecimal("1200"), "x")).isSameAs(r);
        assertThat(a1.getBalance()).isEqualByComparingTo("6200");                                   // not twice

        assertThatThrownBy(() -> money.refund(7L, 1L, "refund-x", "payment-9", new BigDecimal("1201"), "x"))
                .isInstanceOf(BankingException.RuleViolation.class);
        assertThatThrownBy(() -> money.refund(8L, 1L, "refund-y", "payment-9", BigDecimal.ONE, "x"))
                .isInstanceOf(BankingException.NotFound.class);                                   // not that customer's payment
        when(movements.findByReference("payment-77")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> money.refund(7L, 1L, "refund-z", "payment-77", BigDecimal.ONE, "x"))
                .isInstanceOf(BankingException.NotFound.class);
    }
}
