package com.pgmanagement.eureka;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "EUREKA_USERNAME=test-admin",
                "EUREKA_PASSWORD=test-secret"
        })
class EurekaServerApplicationTests {

    @Autowired
    private TestRestTemplate anonymous;

    @Autowired
    private TestRestTemplate authenticated;

    @Test
    void healthIsPublicForDockerHealthChecks() {
        ResponseEntity<String> response = anonymous.getForEntity("/actuator/health", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("\"status\":\"UP\"");
    }

    @Test
    void registryRequiresCredentials() {
        ResponseEntity<String> response = anonymous.getForEntity("/eureka/apps", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void registryAcceptsConfiguredCredentials() {
        ResponseEntity<String> response = authenticated
                .withBasicAuth("test-admin", "test-secret")
                .getForEntity("/eureka/apps", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void wrongPasswordIsRejected() {
        ResponseEntity<String> response = authenticated
                .withBasicAuth("test-admin", "wrong")
                .getForEntity("/eureka/apps", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
