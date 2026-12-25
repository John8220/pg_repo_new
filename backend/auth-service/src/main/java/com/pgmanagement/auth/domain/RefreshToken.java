package com.pgmanagement.auth.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * A refresh token, stored only as a SHA-256 hash. The raw token exists only in the login response.
 * Index names match infra/mongo/scripts/init-schema.js.
 */
@Document(collection = "refresh_tokens")
public class RefreshToken {

    @Id
    private String id;

    @Indexed(name = "userId")
    private String userId;

    @Indexed(name = "tokenHash_unique", unique = true)
    private String tokenHash;

    /** TTL index: MongoDB removes the document at expiresAt. */
    @Indexed(name = "expiresAt_ttl", expireAfterSeconds = 0)
    private Instant expiresAt;

    private boolean revoked;

    /** Optimistic lock. Two concurrent refreshes with the same token cannot both succeed. */
    @Version
    private Long version;

    protected RefreshToken() {
        // for Spring Data
    }

    public RefreshToken(String userId, String tokenHash, Instant expiresAt) {
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    public String getUserId() {
        return userId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public boolean isRevoked() {
        return revoked;
    }

    public void revoke() {
        this.revoked = true;
    }
}
