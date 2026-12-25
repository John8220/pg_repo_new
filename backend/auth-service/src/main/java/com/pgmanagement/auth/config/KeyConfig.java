package com.pgmanagement.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.pgmanagement.common.security.PemKeys;
import org.springframework.core.io.ResourceLoader;

import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

@Configuration
public class KeyConfig {

    @Bean
    RSAPrivateKey jwtPrivateKey(ResourceLoader resourceLoader, AuthProperties props) throws Exception {
        return PemKeys.readPrivateKey(resourceLoader.getResource(props.jwt().privateKeyLocation()));
    }

    /**
     * Also checks that the public key matches the private key. A mismatch would issue tokens that
     * every service rejects, so startup fails instead.
     */
    @Bean
    RSAPublicKey jwtPublicKey(ResourceLoader resourceLoader, AuthProperties props, RSAPrivateKey jwtPrivateKey)
            throws Exception {
        RSAPublicKey publicKey = PemKeys.readPublicKey(resourceLoader.getResource(props.jwt().publicKeyLocation()));
        if (!publicKey.getModulus().equals(jwtPrivateKey.getModulus())) {
            throw new IllegalStateException("JWT public key does not match the private key");
        }
        return publicKey;
    }
}
