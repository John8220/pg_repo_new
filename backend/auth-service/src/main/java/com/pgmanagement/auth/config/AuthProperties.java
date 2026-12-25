package com.pgmanagement.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Settings under the "auth" prefix. All values come from application.yml, which reads environment variables.
 */
@ConfigurationProperties(prefix = "auth")
public record AuthProperties(
        Jwt jwt,
        Duration accessTokenTtl,
        Duration refreshTokenTtl,
        Bootstrap bootstrap) {

    /**
     * @param issuer             value of the "iss" claim; the gateway must expect the same value
     * @param privateKeyLocation PKCS#8 PEM private key used to sign access tokens (this service only)
     * @param publicKeyLocation  PEM public key that matches the private key; used to verify tokens here
     */
    public record Jwt(String issuer, String privateKeyLocation, String publicKeyLocation) {
    }

    /**
     * Credentials for the first ADMIN account, created only when the users collection is empty.
     */
    public record Bootstrap(String adminEmail, String adminPassword) {
    }
}
