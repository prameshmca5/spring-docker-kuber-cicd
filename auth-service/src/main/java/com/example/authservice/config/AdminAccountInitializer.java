package com.example.authservice.config;

import com.example.authservice.entity.User;
import com.example.authservice.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Makes sure the bank's admin user exists with ROLE_ADMIN and the configured
 * password (APP_ADMIN_USERNAME / APP_ADMIN_PASSWORD, from Vault
 * secret/banking/<env>/auth via ansible/deploy.yml). Runs at every start, so
 * a password changed in Vault applies on the next deploy. Registration always
 * creates ROLE_USER; this is the only way to get an admin.
 */
@Component
public class AdminAccountInitializer implements ApplicationRunner {
    static final String ADMIN_ROLE = "ROLE_ADMIN";
    private static final Logger log = LoggerFactory.getLogger(AdminAccountInitializer.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String username;
    private final String password;
    private final String email;

    public AdminAccountInitializer(UserRepository users, PasswordEncoder encoder,
                                   @Value("${app.admin.username:}") String username,
                                   @Value("${app.admin.password:}") String password,
                                   @Value("${app.admin.email:admin@cloudbank.local}") String email) {
        this.users = users;
        this.encoder = encoder;
        this.username = username;
        this.password = password;
        this.email = email;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (username.isBlank() || password.isBlank()) {
            log.info("No admin account configured (app.admin.username / app.admin.password)");
            return;
        }
        User admin = users.findByUsername(username).orElseGet(() -> new User(username, email, null, ADMIN_ROLE));
        boolean changed = admin.getId() == null || !ADMIN_ROLE.equals(admin.getRole())
                || admin.getPassword() == null || !encoder.matches(password, admin.getPassword());
        if (!changed) {
            log.info("Admin account '{}' is up to date", username);
            return;
        }
        admin.setRole(ADMIN_ROLE);
        admin.setPassword(encoder.encode(password));
        users.save(admin);
        log.info("Admin account '{}' created or updated", username);
    }
}
