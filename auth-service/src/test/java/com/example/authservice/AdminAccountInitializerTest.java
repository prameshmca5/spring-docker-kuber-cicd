package com.example.authservice;

import com.example.authservice.config.AdminAccountInitializer;
import com.example.authservice.entity.User;
import com.example.authservice.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminAccountInitializerTest {

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);

    private AdminAccountInitializer init(String user, String pass) {
        return new AdminAccountInitializer(users, encoder, user, pass, "admin@cloudbank.local");
    }

    @Test
    void createsTheAdminWhenMissing() {
        when(users.findByUsername("bankadmin")).thenReturn(Optional.empty());
        init("bankadmin", "s3cret-pass").run(null);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo("ROLE_ADMIN");
        assertThat(saved.getValue().getEmail()).isEqualTo("admin@cloudbank.local");
        assertThat(encoder.matches("s3cret-pass", saved.getValue().getPassword())).isTrue();
    }

    @Test
    void promotesAndResetsAnExistingUserOfThatName() {
        User existing = new User("bankadmin", "x@y.z", encoder.encode("old"), "ROLE_USER");
        existing.setId(3L);
        when(users.findByUsername("bankadmin")).thenReturn(Optional.of(existing));
        init("bankadmin", "new-pass").run(null);

        verify(users).save(existing);
        assertThat(existing.getRole()).isEqualTo("ROLE_ADMIN");
        assertThat(encoder.matches("new-pass", existing.getPassword())).isTrue();
    }

    @Test
    void updatesOnlyThePasswordWhenItChanged() {
        User admin = new User("bankadmin", "x@y.z", encoder.encode("old"), "ROLE_ADMIN");
        admin.setId(3L);
        when(users.findByUsername("bankadmin")).thenReturn(Optional.of(admin));
        init("bankadmin", "rotated").run(null);
        assertThat(encoder.matches("rotated", admin.getPassword())).isTrue();
        verify(users).save(admin);
    }

    @Test
    void leavesAnUpToDateAdminAlone() {
        User admin = new User("bankadmin", "x@y.z", encoder.encode("same"), "ROLE_ADMIN");
        admin.setId(3L);
        when(users.findByUsername("bankadmin")).thenReturn(Optional.of(admin));
        init("bankadmin", "same").run(null);
        verify(users, never()).save(any());
    }

    @Test
    void doesNothingWithoutConfiguration() {
        init("", "x").run(null);
        init("bankadmin", "").run(null);
        verifyNoInteractions(users);
    }
}
