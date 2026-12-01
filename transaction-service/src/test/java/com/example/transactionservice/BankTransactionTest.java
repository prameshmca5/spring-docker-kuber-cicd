package com.example.transactionservice;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class BankTransactionTest {

    @Test
    void holdsItsFieldsAndDefaultsTheTimestamp() {
        BankTransaction t = new BankTransaction();
        assertThat(t.getTimestamp()).isNotNull();

        LocalDateTime at = LocalDateTime.of(2026, 12, 1, 9, 30);
        t.setId(1L);
        t.setAccountId(42L);
        t.setAmount(99.0);
        t.setType("DEBIT");
        t.setDescription("Rent");
        t.setTimestamp(at);

        assertThat(t.getId()).isEqualTo(1L);
        assertThat(t.getAccountId()).isEqualTo(42L);
        assertThat(t.getAmount()).isEqualTo(99.0);
        assertThat(t.getType()).isEqualTo("DEBIT");
        assertThat(t.getDescription()).isEqualTo("Rent");
        assertThat(t.getTimestamp()).isEqualTo(at);
    }

    @Test
    void notificationEventMatchesTheConsumerShape() {
        NotificationEvent e = new NotificationEvent(42L, "TRANSACTION_CREATED", "Debited 99.00");
        assertThat(e.eventType()).isEqualTo("TRANSACTION_CREATED");
        assertThat(e.message()).isEqualTo("Debited 99.00");
    }
}
