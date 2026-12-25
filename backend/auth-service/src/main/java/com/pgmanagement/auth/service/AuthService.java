package com.pgmanagement.auth.service;

import com.pgmanagement.auth.config.AuthProperties;
import com.pgmanagement.auth.domain.RefreshToken;
import com.pgmanagement.auth.domain.RefreshTokenRepository;
import com.pgmanagement.auth.domain.Role;
import com.pgmanagement.auth.domain.UserAccount;
import com.pgmanagement.auth.domain.UserRepository;
import com.pgmanagement.auth.token.AccessTokenIssuer;
import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Login, refresh-token rotation, logout, and user creation.
 *
 * Refresh tokens are opaque random strings. Only their SHA-256 hash is stored, so a database leak does not
 * expose usable tokens. Each refresh revokes the old token and issues a new one. Reusing a revoked token
 * is treated as theft and revokes every session for that user.
 */
@Service
public class AuthService {

    public static final int MIN_PASSWORD_LENGTH = 12;

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenIssuer accessTokens;
    private final Duration refreshTokenTtl;

    /** A BCrypt hash of a random string. Checked when the email is unknown so timing does not reveal accounts. */
    private final String decoyHash;

    public AuthService(UserRepository users,
                       RefreshTokenRepository refreshTokens,
                       PasswordEncoder passwordEncoder,
                       AccessTokenIssuer accessTokens,
                       AuthProperties props) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.accessTokens = accessTokens;
        this.refreshTokenTtl = props.refreshTokenTtl();
        this.decoyHash = passwordEncoder.encode(randomToken());
    }

    public TokenPair login(String email, String password) {
        Optional<UserAccount> found = users.findByEmail(normalise(email));
        if (found.isEmpty()) {
            passwordEncoder.matches(password, decoyHash);
            throw invalidCredentials();
        }
        UserAccount user = found.get();
        boolean passwordMatches = passwordEncoder.matches(password, user.getPasswordHash());
        if (!passwordMatches || !user.isEnabled()) {
            throw invalidCredentials();
        }
        return issueTokens(user);
    }

    public TokenPair refresh(String rawRefreshToken) {
        RefreshToken stored = refreshTokens.findByTokenHash(hash(rawRefreshToken))
                .orElseThrow(AuthService::invalidRefresh);

        if (stored.isRevoked()) {
            // A rotated token came back. Someone else may hold a copy, so end every session for this user.
            revokeAllSessions(stored.getUserId());
            throw invalidRefresh();
        }
        if (!stored.getExpiresAt().isAfter(Instant.now())) {
            throw invalidRefresh();
        }

        stored.revoke();
        // @Version: if two requests race with the same token, the second save fails and returns 409.
        refreshTokens.save(stored);

        UserAccount user = users.findById(stored.getUserId())
                .filter(UserAccount::isEnabled)
                .orElseThrow(AuthService::invalidRefresh);
        return issueTokens(user);
    }

    /** Idempotent: an unknown or already-revoked token is not an error. */
    public void logout(String rawRefreshToken) {
        refreshTokens.findByTokenHash(hash(rawRefreshToken)).ifPresent(token -> {
            if (!token.isRevoked()) {
                token.revoke();
                refreshTokens.save(token);
            }
        });
    }

    public UserAccount createUser(String email, String password, List<Role> roles) {
        String normalised = normalise(email);
        if (users.existsByEmail(normalised)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "A user with this email already exists");
        }
        return users.save(new UserAccount(normalised, passwordEncoder.encode(password), roles));
    }

    private TokenPair issueTokens(UserAccount user) {
        String rawRefresh = randomToken();
        refreshTokens.save(new RefreshToken(user.getId(), hash(rawRefresh), Instant.now().plus(refreshTokenTtl)));
        return new TokenPair(accessTokens.issue(user), rawRefresh, accessTokens.ttlSeconds());
    }

    private void revokeAllSessions(String userId) {
        List<RefreshToken> active = refreshTokens.findByUserIdAndRevokedFalse(userId);
        active.forEach(RefreshToken::revoke);
        refreshTokens.saveAll(active);
    }

    static String normalise(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return URL_ENCODER.encodeToString(bytes);
    }

    private static BusinessException invalidCredentials() {
        return new BusinessException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password");
    }

    private static BusinessException invalidRefresh() {
        return new BusinessException(ErrorCode.UNAUTHENTICATED, "Refresh token is invalid or expired");
    }
}
