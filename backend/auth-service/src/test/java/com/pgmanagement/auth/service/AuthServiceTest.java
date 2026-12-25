package com.pgmanagement.auth.service;

import com.pgmanagement.auth.domain.RefreshToken;
import com.pgmanagement.auth.domain.RefreshTokenRepository;
import com.pgmanagement.auth.domain.Role;
import com.pgmanagement.auth.domain.UserAccount;
import com.pgmanagement.auth.domain.UserRepository;
import com.pgmanagement.auth.support.TestKeys;
import com.pgmanagement.auth.token.AccessTokenIssuer;
import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    private static final String PASSWORD = "correct-horse-battery";

    private final UserRepository users = mock(UserRepository.class);
    private final RefreshTokenRepository tokens = mock(RefreshTokenRepository.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final AuthService service = new AuthService(
            users,
            tokens,
            encoder,
            new AccessTokenIssuer(TestKeys.privateKey(), TestKeys.authProperties()),
            TestKeys.authProperties());

    @Test
    void loginIssuesTokensAndStoresOnlyTheRefreshTokenHash() {
        when(users.findByEmail("alice@example.com")).thenReturn(Optional.of(activeUser()));

        TokenPair pair = service.login("  Alice@Example.com ", PASSWORD);

        assertThat(pair.accessToken()).isNotBlank();
        assertThat(pair.expiresIn()).isEqualTo(900);

        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(tokens).save(saved.capture());
        assertThat(saved.getValue().getTokenHash()).isEqualTo(AuthService.hash(pair.refreshToken()));
        assertThat(saved.getValue().getTokenHash()).isNotEqualTo(pair.refreshToken());
    }

    @Test
    void wrongPasswordIsRejectedAsInvalidCredentials() {
        when(users.findByEmail("alice@example.com")).thenReturn(Optional.of(activeUser()));

        assertThatThrownBy(() -> service.login("alice@example.com", "wrong-password-value"))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS));
    }

    @Test
    void unknownEmailGivesTheSameErrorAsAWrongPassword() {
        when(users.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login("nobody@example.com", PASSWORD))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS));
    }

    @Test
    void disabledAccountCannotLogInEvenWithTheCorrectPassword() {
        UserAccount user = activeUser();
        user.disable();
        when(users.findByEmail("alice@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.login("alice@example.com", PASSWORD))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.INVALID_CREDENTIALS));
    }

    @Test
    void refreshRotatesTheTokenAndRevokesTheOldOne() {
        String raw = "raw-refresh-token-value";
        RefreshToken stored = new RefreshToken("u-1", AuthService.hash(raw), Instant.now().plusSeconds(3600));
        when(tokens.findByTokenHash(AuthService.hash(raw))).thenReturn(Optional.of(stored));
        when(users.findById("u-1")).thenReturn(Optional.of(activeUser()));

        TokenPair pair = service.refresh(raw);

        assertThat(stored.isRevoked()).isTrue();
        assertThat(pair.refreshToken()).isNotEqualTo(raw);
        assertThat(pair.accessToken()).isNotBlank();
    }

    @Test
    void reuseOfARevokedRefreshTokenRevokesEveryOtherSessionToo() {
        String raw = "already-rotated-token";
        RefreshToken revoked = new RefreshToken("u-1", AuthService.hash(raw), Instant.now().plusSeconds(3600));
        revoked.revoke();
        RefreshToken otherSession = new RefreshToken("u-1", AuthService.hash("other"), Instant.now().plusSeconds(3600));
        when(tokens.findByTokenHash(AuthService.hash(raw))).thenReturn(Optional.of(revoked));
        when(tokens.findByUserIdAndRevokedFalse("u-1")).thenReturn(List.of(otherSession));

        assertThatThrownBy(() -> service.refresh(raw))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));

        assertThat(otherSession.isRevoked()).isTrue();
        verify(tokens).saveAll(List.of(otherSession));
    }

    @Test
    void expiredRefreshTokenIsRejected() {
        String raw = "expired-token";
        RefreshToken stored = new RefreshToken("u-1", AuthService.hash(raw), Instant.now().minusSeconds(1));
        when(tokens.findByTokenHash(AuthService.hash(raw))).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> service.refresh(raw))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
    }

    @Test
    void unknownRefreshTokenIsRejected() {
        when(tokens.findByTokenHash(AuthService.hash("made-up"))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.refresh("made-up"))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
    }

    @Test
    void logoutRevokesTheTokenAndIsIdempotent() {
        String raw = "logout-me";
        RefreshToken stored = new RefreshToken("u-1", AuthService.hash(raw), Instant.now().plusSeconds(3600));
        when(tokens.findByTokenHash(AuthService.hash(raw))).thenReturn(Optional.of(stored));

        service.logout(raw);
        service.logout(raw);
        service.logout("never-issued");

        assertThat(stored.isRevoked()).isTrue();
        verify(tokens, never()).saveAll(any());
    }

    @Test
    void createUserNormalisesEmailAndStoresABcryptHashNotThePassword() {
        when(users.existsByEmail("bob@example.com")).thenReturn(false);
        when(users.save(any(UserAccount.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserAccount created = service.createUser("Bob@Example.com", "a-long-password-1", List.of(Role.RESIDENT));

        assertThat(created.getEmail()).isEqualTo("bob@example.com");
        assertThat(created.getPasswordHash()).isNotEqualTo("a-long-password-1");
        assertThat(encoder.matches("a-long-password-1", created.getPasswordHash())).isTrue();
        assertThat(created.getRoles()).containsExactly(Role.RESIDENT);
    }

    @Test
    void createUserRejectsADuplicateEmail() {
        when(users.existsByEmail("bob@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.createUser("bob@example.com", "a-long-password-1", List.of(Role.RESIDENT)))
                .isInstanceOfSatisfying(BusinessException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_RESOURCE));
        verify(users, never()).save(any());
    }

    private UserAccount activeUser() {
        UserAccount user = new UserAccount("alice@example.com", encoder.encode(PASSWORD), List.of(Role.MANAGER));
        ReflectionTestUtils.setField(user, "id", "u-1");
        return user;
    }
}
