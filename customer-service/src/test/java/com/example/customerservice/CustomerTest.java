package com.example.customerservice;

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

        assertThat(c.getId()).isEqualTo(1L);
        assertThat(c.getFirstName()).isEqualTo("Jane");
        assertThat(c.getLastName()).isEqualTo("Doe");
        assertThat(c.getEmail()).isEqualTo("jane@example.com");
    }
}
