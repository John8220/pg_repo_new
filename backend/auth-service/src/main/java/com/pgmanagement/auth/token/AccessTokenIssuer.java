package com.pgmanagement.auth.token;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.pgmanagement.auth.config.AuthProperties;
import com.pgmanagement.auth.domain.Role;
import com.pgmanagement.auth.domain.UserAccount;
import org.springframework.stereotype.Component;

import java.security.interfaces.RSAPrivateKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * Signs short-lived RS256 access tokens. Claims:
 *   sub    user id (the gateway forwards it as X-User-Id)
 *   roles  list of role names (the gateway forwards them as X-User-Roles)
 *   email, iss, iat, exp, jti
 */
@Component
public class AccessTokenIssuer {

    private final RSAPrivateKey privateKey;
    private final String issuer;
    private final Duration ttl;

    public AccessTokenIssuer(RSAPrivateKey privateKey, AuthProperties props) {
        this.privateKey = privateKey;
        this.issuer = props.jwt().issuer();
        this.ttl = props.accessTokenTtl();
    }

    public String issue(UserAccount user) {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(user.getId())
                .issuer(issuer)
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(ttl)))
                .claim("email", user.getEmail())
                .claim("roles", user.getRoles().stream().map(Role::name).toList())
                .build();
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
            jwt.sign(new RSASSASigner(privateKey));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Failed to sign access token", e);
        }
    }

    public long ttlSeconds() {
        return ttl.toSeconds();
    }
}
