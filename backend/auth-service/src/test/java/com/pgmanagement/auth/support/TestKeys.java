package com.pgmanagement.auth.support;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.pgmanagement.auth.config.AuthProperties;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;

/**
 * Test-only RSA key pair. Written to temp PEM files so the service loads keys the same way it does in production.
 */
public final class TestKeys {

    public static final String ISSUER = "pg-management-auth";

    private static final KeyPair PAIR = generate();

    private TestKeys() {
    }

    public static RSAPrivateKey privateKey() {
        return (RSAPrivateKey) PAIR.getPrivate();
    }

    public static RSAPublicKey publicKey() {
        return (RSAPublicKey) PAIR.getPublic();
    }

    public static AuthProperties authProperties() {
        return new AuthProperties(
                new AuthProperties.Jwt(ISSUER, "unused", "unused"),
                Duration.ofMinutes(15),
                Duration.ofDays(7),
                new AuthProperties.Bootstrap("", ""));
    }

    /** A token that the service's own decoder accepts, for the given subject and roles. */
    public static String tokenFor(String subject, List<String> roles) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .subject(subject)
                    .issuer(ISSUER)
                    .issueTime(new Date())
                    .expirationTime(Date.from(Instant.now().plusSeconds(600)))
                    .claim("roles", roles)
                    .build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
            jwt.sign(new RSASSASigner(privateKey()));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static void register(DynamicPropertyRegistry registry) {
        try {
            Path privatePem = Files.createTempFile("auth-private", ".pem");
            Path publicPem = Files.createTempFile("auth-public", ".pem");
            privatePem.toFile().deleteOnExit();
            publicPem.toFile().deleteOnExit();
            Files.writeString(privatePem, pem("PRIVATE KEY", PAIR.getPrivate().getEncoded()));
            Files.writeString(publicPem, pem("PUBLIC KEY", PAIR.getPublic().getEncoded()));

            registry.add("auth.jwt.issuer", () -> ISSUER);
            registry.add("auth.jwt.private-key-location", () -> privatePem.toUri().toString());
            registry.add("auth.jwt.public-key-location", () -> publicPem.toUri().toString());
            registry.add("auth.access-token-ttl", () -> "15m");
            registry.add("auth.refresh-token-ttl", () -> "7d");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String pem(String label, byte[] der) {
        String body = Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(der);
        return "-----BEGIN " + label + "-----\n" + body + "\n-----END " + label + "-----\n";
    }

    private static KeyPair generate() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
