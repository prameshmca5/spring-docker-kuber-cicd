package com.example.accountservice;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AccountTest {

    @Test
    void holdsItsFields() {
        Account a = new Account();
        a.setId(1L);
        a.setCustomerId(42L);
        a.setBalance(100.5);
        a.setAccountType("SAVINGS");

        assertThat(a.getId()).isEqualTo(1L);
        assertThat(a.getCustomerId()).isEqualTo(42L);
        assertThat(a.getBalance()).isEqualTo(100.5);
        assertThat(a.getAccountType()).isEqualTo("SAVINGS");
    }

    @Test
    void notificationEventMatchesTheConsumerShape() {
        NotificationEvent e = new NotificationEvent(42L, "ACCOUNT_CREATED", "Account opened");
        assertThat(e.customerId()).isEqualTo(42L);
        assertThat(e.eventType()).isEqualTo("ACCOUNT_CREATED");
        assertThat(e.message()).isEqualTo("Account opened");
    }
}
