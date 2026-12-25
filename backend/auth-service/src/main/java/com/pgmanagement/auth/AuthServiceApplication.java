package com.pgmanagement.auth;

import com.pgmanagement.auth.config.AuthProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Issues tokens. Only this service holds the RSA private key; the gateway and the other services verify
 * tokens with the public key.
 *
 * scanBasePackages includes pg-common so the shared error handler is registered.
 */
@SpringBootApplication(scanBasePackages = {"com.pgmanagement.auth", "com.pgmanagement.common"})
@EnableScheduling
@EnableConfigurationProperties(AuthProperties.class)
public class AuthServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }
}
