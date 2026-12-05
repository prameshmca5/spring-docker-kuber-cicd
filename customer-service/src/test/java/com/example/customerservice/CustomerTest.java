package com.example.customerservice;

import com.example.customerservice.domain.Customer;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CustomerTest {

    @Test
    void holdsItsFields() {
        Customer c = new Customer();
        c.setId(1L);
        c.setFirstName("Jane");
        c.setLastName("Doe");
        c.setEmail("jane@example.com");
        c.setPhone("123");
        c.setCity("Chennai");
        java.time.LocalDateTime at = java.time.LocalDateTime.of(2026, 12, 1, 9, 0);
        c.setCreatedAt(at);

        assertThat(c.getId()).isEqualTo(1L);
        assertThat(c.getFirstName()).isEqualTo("Jane");
        assertThat(c.getLastName()).isEqualTo("Doe");
        assertThat(c.getEmail()).isEqualTo("jane@example.com");
        assertThat(c.getPhone()).isEqualTo("123");
        assertThat(c.getCity()).isEqualTo("Chennai");
        assertThat(c.getCreatedAt()).isEqualTo(at);
    }
}
