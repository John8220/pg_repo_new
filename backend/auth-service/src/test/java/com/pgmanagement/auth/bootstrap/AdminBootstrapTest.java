package com.pgmanagement.auth.bootstrap;

import com.pgmanagement.auth.config.AuthProperties;
import com.pgmanagement.auth.domain.Role;
import com.pgmanagement.auth.domain.UserRepository;
import com.pgmanagement.auth.service.AuthService;
import com.pgmanagement.auth.support.TestKeys;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminBootstrapTest {

    private final UserRepository users = mock(UserRepository.class);
    private final AuthService auth = mock(AuthService.class);

    @Test
    void createsTheFirstAdminWhenNoUsersExist() throws Exception {
        when(users.count()).thenReturn(0L);

        bootstrap("admin@example.com", "a-strong-bootstrap-password").run(new DefaultApplicationArguments());

        verify(auth).createUser(eq("admin@example.com"), eq("a-strong-bootstrap-password"), eq(List.of(Role.ADMIN)));
    }

    @Test
    void doesNothingWhenUsersAlreadyExist() throws Exception {
        when(users.count()).thenReturn(3L);

        bootstrap("admin@example.com", "a-strong-bootstrap-password").run(new DefaultApplicationArguments());

        verify(auth, never()).createUser(anyString(), anyString(), anyList());
    }

    @Test
    void doesNothingWithoutAnEmailConfigured() throws Exception {
        when(users.count()).thenReturn(0L);

        bootstrap("", "").run(new DefaultApplicationArguments());

        verify(auth, never()).createUser(anyString(), anyString(), anyList());
    }

    @Test
    void refusesToStartWithAWeakBootstrapPassword() {
        when(users.count()).thenReturn(0L);

        assertThatThrownBy(() -> bootstrap("admin@example.com", "short").run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BOOTSTRAP_ADMIN_PASSWORD");
        verify(auth, never()).createUser(anyString(), anyString(), anyList());
    }

    private AdminBootstrap bootstrap(String email, String password) {
        AuthProperties base = TestKeys.authProperties();
        AuthProperties props = new AuthProperties(
                base.jwt(), Duration.ofMinutes(15), Duration.ofDays(7),
                new AuthProperties.Bootstrap(email, password));
        return new AdminBootstrap(props, users, auth);
    }
}
