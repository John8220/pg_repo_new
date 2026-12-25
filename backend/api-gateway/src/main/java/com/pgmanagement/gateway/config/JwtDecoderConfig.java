package com.pgmanagement.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;

import java.security.interfaces.RSAPublicKey;

/**
 * Verifies RS256 access tokens issued by the Auth Service. The gateway holds only the public key,
 * so it can verify tokens but never mint them.
 *
 * Startup fails if the key file is missing or unreadable: running without verification is never acceptable.
 */
@Configuration
public class JwtDecoderConfig {

    @Bean
    ReactiveJwtDecoder jwtDecoder(
            ResourceLoader resourceLoader,
            @Value("${gateway.security.jwt.public-key-location}") String publicKeyLocation,
            @Value("${gateway.security.jwt.issuer}") String issuer) throws Exception {

        RSAPublicKey publicKey = PemKeys.readRsaPublicKey(resourceLoader.getResource(publicKeyLocation));

        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withPublicKey(publicKey).build();
        // Checks signature, expiry, and issuer.
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        return decoder;
    }
}
