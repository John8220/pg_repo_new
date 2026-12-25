package com.pgmanagement.gateway.support;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;

/**
 * Test-only key pair and token signer. The public key is written to a temp PEM file that the gateway loads,
 * exactly as it would load the Auth Service's key in production.
 */
public final class TestTokens {

    public static final String ISSUER = "pg-management-auth";

    private static final KeyPair TRUSTED = generate();
    private static final KeyPair UNTRUSTED = generate();

    private TestTokens() {
    }

    public static Path writeTrustedPublicKeyPem() {
        try {
            Path file = Files.createTempFile("jwt-public", ".pem");
            String base64 = Base64.getMimeEncoder(64, "\n".getBytes())
                    .encodeToString(TRUSTED.getPublic().getEncoded());
            Files.writeString(file, "-----BEGIN PUBLIC KEY-----\n" + base64 + "\n-----END PUBLIC KEY-----\n");
            file.toFile().deleteOnExit();
            return file;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Signed with the trusted key, valid for 10 minutes. */
    public static String valid(String subject, List<String> roles) {
        return sign(TRUSTED.getPrivate(), subject, roles, ISSUER, Instant.now().plusSeconds(600));
    }

    public static String expired(String subject, List<String> roles) {
        return sign(TRUSTED.getPrivate(), subject, roles, ISSUER, Instant.now().minusSeconds(60));
    }

    public static String wrongIssuer(String subject, List<String> roles) {
        return sign(TRUSTED.getPrivate(), subject, roles, "someone-else", Instant.now().plusSeconds(600));
    }

    /** Correct claims, but signed with a key the gateway does not trust. */
    public static String forged(String subject, List<String> roles) {
        return sign(UNTRUSTED.getPrivate(), subject, roles, ISSUER, Instant.now().plusSeconds(600));
    }

    private static String sign(java.security.PrivateKey key, String subject, List<String> roles,
                               String issuer, Instant expiresAt) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .subject(subject)
                    .issuer(issuer)
                    .issueTime(new Date())
                    .expirationTime(Date.from(expiresAt))
                    .claim("roles", roles)
                    .build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
            jwt.sign(new RSASSASigner((RSAPrivateKey) key));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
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

    static RSAPublicKey trustedPublicKey() {
        return (RSAPublicKey) TRUSTED.getPublic();
    }
}
