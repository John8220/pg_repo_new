package com.pgmanagement.auth.bootstrap;

import com.pgmanagement.auth.config.AuthProperties;
import com.pgmanagement.auth.domain.Role;
import com.pgmanagement.auth.domain.UserRepository;
import com.pgmanagement.auth.service.AuthService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Creates the first ADMIN when the users collection is empty. Without this, nobody could create users.
 * It runs only once, when there are no users, and only if BOOTSTRAP_ADMIN_EMAIL is set.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AuthProperties props;
    private final UserRepository users;
    private final AuthService auth;

    public AdminBootstrap(AuthProperties props, UserRepository users, AuthService auth) {
        this.props = props;
        this.users = users;
        this.auth = auth;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            return;
        }
        String email = props.bootstrap().adminEmail();
        String password = props.bootstrap().adminPassword();
        if (email == null || email.isBlank()) {
            log.warn("No users exist and BOOTSTRAP_ADMIN_EMAIL is not set. No admin account was created.");
            return;
        }
        if (password == null || password.length() < AuthService.MIN_PASSWORD_LENGTH) {
            // Fail fast: an unset or weak bootstrap password must not create an admin.
            throw new IllegalStateException("BOOTSTRAP_ADMIN_PASSWORD must be at least "
                    + AuthService.MIN_PASSWORD_LENGTH + " characters");
        }
        auth.createUser(email, password, List.of(Role.ADMIN));
        log.info("Created the bootstrap ADMIN account");
    }
}
