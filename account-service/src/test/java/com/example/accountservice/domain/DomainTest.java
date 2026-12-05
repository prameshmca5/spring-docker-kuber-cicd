package com.example.accountservice.domain;

import com.example.platform.web.BankingException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DomainTest {

    static Account account(long id, long customer, String number, String balance, AccountType type) {
        Account a = new Account(customer, type, number);
        ReflectionTestUtils.setField(a, "id", id);
        if (new BigDecimal(balance).signum() > 0) {
            a.credit(new BigDecimal(balance));
        }
        return a;
    }

    @Test
    void balanceChangesOnlyThroughDebitAndCredit() {
        Account a = account(1, 7, "CB1", "100", AccountType.SAVINGS);
        a.debit(new BigDecimal("30.50"));
        assertThat(a.getBalance()).isEqualByComparingTo("69.50");
        assertThatThrownBy(() -> a.debit(new BigDecimal("70")))
                .isInstanceOf(BankingException.RuleViolation.class).hasMessage("Insufficient funds");
        assertThat(((BankingException) catchIt(() -> a.debit(new BigDecimal("70")))).details()).containsExactly("Available balance is 69.50");
        assertThatThrownBy(() -> a.credit(BigDecimal.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> a.debit(null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(a.isOwnedBy(7L)).isTrue();
        assertThat(a.isOwnedBy(8L)).isFalse();
        assertThat(a.type()).isEqualTo(AccountType.SAVINGS);
        assertThat(a.getAccountType()).isEqualTo("SAVINGS");
        assertThat(a.getCustomerId()).isEqualTo(7L);
        assertThat(a.getCreatedAt()).isNotNull();
        assertThat(a.getVersion()).isNull();
    }

    private static Throwable catchIt(Runnable r) {
        try { r.run(); return null; } catch (Throwable t) { return t; }
    }

    @Test
    void movementKeepsItsReasons() {
        Account from = account(1, 7, "CB1", "0", AccountType.SAVINGS);
        Movement blocked = new Movement("TRF-1", Movement.Kind.TRANSFER, Movement.Status.BLOCKED, 7L, from, null, "CB9",
                new BigDecimal("5"), "x", List.of("A", "B"));
        assertThat(blocked.reasonList()).containsExactly("A", "B");
        assertThat(blocked.getReasons()).isEqualTo("A; B");
        assertThat(blocked.getToNumber()).isEqualTo("CB9");
        assertThat(blocked.getFromNumber()).isEqualTo("CB1");
        assertThat(blocked.getFromAccountId()).isEqualTo(1L);
        assertThat(blocked.getToAccountId()).isNull();
        Movement deposit = new Movement("DEP-1", Movement.Kind.DEPOSIT, Movement.Status.COMPLETED, 7L, null, from, null,
                new BigDecimal("5"), "Opening deposit", null);
        assertThat(deposit.reasonList()).isEmpty();
        assertThat(deposit.getFromAccountId()).isNull();
        assertThat(deposit.getToNumber()).isEqualTo("CB1");
        assertThat(deposit.getKind()).isEqualTo(Movement.Kind.DEPOSIT);
        assertThat(deposit.getReference()).isEqualTo("DEP-1");
        assertThat(deposit.getCustomerId()).isEqualTo(7L);
        assertThat(deposit.getDescription()).isEqualTo("Opening deposit");
        assertThat(deposit.getCreatedAt()).isNotNull();
        assertThat(deposit.getId()).isNull();
    }

    @Test
    void ledgerPostingsAreBalanced() {
        Account a = account(1, 7, "CB1", "0", AccountType.SAVINGS);
        Account b = account(2, 8, "CB2", "0", AccountType.CURRENT);
        BigDecimal amt = new BigDecimal("12.50");
        for (LedgerPosting p : List.of(LedgerPosting.transfer("T", a, b, amt, "d"), LedgerPosting.deposit("D", a, amt, "d"),
                LedgerPosting.billPayment("B", a, amt, "d"))) {
            BigDecimal debits = p.entries().stream().filter(e -> e.direction().equals("DEBIT")).map(LedgerPosting.Entry::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal credits = p.entries().stream().filter(e -> e.direction().equals("CREDIT")).map(LedgerPosting.Entry::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            assertThat(debits).isEqualByComparingTo(credits);
            assertThat(p.occurredAt()).isNotNull();
        }
        assertThat(LedgerPosting.deposit("D", a, amt, "d").entries().get(0).account()).isEqualTo(LedgerPosting.CASH);
        assertThat(LedgerPosting.billPayment("B", a, amt, "d").entries().get(1).account()).isEqualTo(LedgerPosting.BILLERS);
        assertThat(LedgerPosting.transfer("T", a, b, amt, "d").entries().get(1).accountId()).isEqualTo(2L);
    }

    private static TransferRules.Facts facts(AccountType t, String amount, String today, boolean newPayee, int recent, String avg, int history) {
        return new TransferRules.Facts(t, new BigDecimal(amount), new BigDecimal(today), newPayee, recent,
                avg == null ? null : new BigDecimal(avg), history);
    }

    @Test
    void anOrdinaryTransferPasses() {
        assertThat(TransferRules.evaluate(facts(AccountType.SAVINGS, "2500", "0", false, 0, "2000", 10))).isEmpty();
    }

    @Test
    void limitsDependOnTheAccountType() {
        assertThat(TransferRules.evaluate(facts(AccountType.SAVINGS, "100001", "0", false, 0, null, 0)))
                .containsExactly("Amount exceeds the savings account per-transfer limit of ₹1,00,000");
        assertThat(TransferRules.evaluate(facts(AccountType.CURRENT, "100001", "0", false, 0, null, 0))).isEmpty();
        assertThat(TransferRules.evaluate(facts(AccountType.SALARY, "60000", "150000", false, 0, null, 0)))
                .containsExactly("Daily limit of ₹2,00,000 would be exceeded (₹1,50,000 already sent today)");
    }

    @Test
    void fraudRules() {
        assertThat(TransferRules.evaluate(facts(AccountType.CURRENT, "50001", "0", true, 0, null, 0)))
                .containsExactly("A first transfer to a new payee is limited to ₹50,000");
        assertThat(TransferRules.evaluate(facts(AccountType.CURRENT, "50000", "0", true, 0, null, 0))).isEmpty();
        assertThat(TransferRules.evaluate(facts(AccountType.SAVINGS, "1000", "0", false, 3, null, 0)))
                .containsExactly("Too many transfers to this payee in 10 minutes");
        assertThat(TransferRules.evaluate(facts(AccountType.SAVINGS, "999", "0", false, 9, null, 0))).isEmpty();
        assertThat(TransferRules.evaluate(facts(AccountType.CURRENT, "30000", "0", false, 0, "2000", 5)))
                .containsExactly("Unusually large compared with your recent transfers (average ₹2,000)");
        assertThat(TransferRules.evaluate(facts(AccountType.CURRENT, "30000", "0", false, 0, "2000", 4))).isEmpty();
        assertThat(TransferRules.evaluate(facts(AccountType.CURRENT, "20000", "0", false, 0, "1000", 9))).isEmpty();
        assertThat(TransferRules.evaluate(facts(AccountType.SAVINGS, "150000", "100000", true, 5, "100", 9))).hasSize(5);
        assertThat(TransferRules.inr(new BigDecimal("12.50"))).isEqualTo("₹12.50");
        assertThat(TransferRules.inr(new BigDecimal("12.05"))).isEqualTo("₹12.05");
        assertThat(TransferRules.inr(new BigDecimal("999"))).isEqualTo("₹999");
        assertThat(TransferRules.inr(new BigDecimal("1234567"))).isEqualTo("₹12,34,567");
        assertThat(TransferRules.inr(new BigDecimal("-2500"))).isEqualTo("-₹2,500");
    }
}
