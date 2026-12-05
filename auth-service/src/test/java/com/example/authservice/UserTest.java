package com.example.authservice;

import com.example.authservice.dto.AuthRequest;
import com.example.authservice.dto.AuthResponse;
import com.example.authservice.dto.RegisterRequest;
import com.example.authservice.entity.User;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserTest {

    @Test
    void settersAndGetters() {
        User u = new User();
        u.setId(1L);
        u.setUsername("alice");
        u.setEmail("alice@example.com");
        u.setPassword("hash");
        u.setRole("ROLE_ADMIN");

        assertThat(u.getId()).isEqualTo(1L);
        assertThat(u.getUsername()).isEqualTo("alice");
        assertThat(u.getEmail()).isEqualTo("alice@example.com");
        assertThat(u.getPassword()).isEqualTo("hash");
        assertThat(u.getRole()).isEqualTo("ROLE_ADMIN");
    }

    @Test
    void recordsCarryTheirFields() {
        assertThat(new AuthRequest("a", "b").username()).isEqualTo("a");
        assertThat(new RegisterRequest("a", "a@x.io", "secret").email()).isEqualTo("a@x.io");
        assertThat(new AuthResponse("t", "Bearer", 1L, "a", "a@x.io", "ROLE_USER").token()).isEqualTo("t");
    }
}
