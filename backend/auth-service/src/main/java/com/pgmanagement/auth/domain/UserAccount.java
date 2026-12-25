package com.pgmanagement.auth.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

/** A login account. Matches the "users" collection in auth_db. */
@Document(collection = "users")
public class UserAccount {

    @Id
    private String id;

    @Indexed(name = "email_unique", unique = true)
    private String email;

    /** BCrypt hash. The plain password is never stored. */
    private String passwordHash;

    private List<Role> roles;

    private boolean enabled = true;

    @Version
    private Long version;

    private Instant createdAt = Instant.now();

    protected UserAccount() {
        // for Spring Data
    }

    public UserAccount(String email, String passwordHash, List<Role> roles) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.roles = List.copyOf(roles);
    }

    public String getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public List<Role> getRoles() {
        return roles;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void disable() {
        this.enabled = false;
    }
}
