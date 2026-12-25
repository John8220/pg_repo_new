package com.pgmanagement.gateway;

import com.pgmanagement.gateway.support.TestTokens;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.util.List;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                // No Eureka server in tests: routed services resolve to no instances, so the gateway answers 503.
                // That 503 is the proof that authentication passed and the route matched.
                "eureka.client.enabled=false",
                "spring.cloud.discovery.enabled=false"
        })
@AutoConfigureWebTestClient
class GatewaySecurityTests {

    @DynamicPropertySource
    static void jwtKey(DynamicPropertyRegistry registry) {
        registry.add("gateway.security.jwt.public-key-location",
                () -> TestTokens.writeTrustedPublicKeyPem().toUri().toString());
    }

    @Autowired
    private WebTestClient client;

    @Test
    void protectedRouteWithoutTokenIsRejectedWithProblemDetail() {
        client.get().uri("/api/residents/123")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .expectHeader().contentTypeCompatibleWith("application/problem+json")
                .expectBody()
                .jsonPath("$.code").isEqualTo("UNAUTHENTICATED")
                .jsonPath("$.traceId").isNotEmpty();
    }

    @Test
    void expiredTokenIsRejected() {
        client.get().uri("/api/residents/123")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.expired("u1", List.of("MANAGER")))
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void tokenFromAnotherIssuerIsRejected() {
        client.get().uri("/api/residents/123")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.wrongIssuer("u1", List.of("MANAGER")))
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void tokenSignedWithAnUntrustedKeyIsRejected() {
        client.get().uri("/api/residents/123")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.forged("u1", List.of("ADMIN")))
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void validTokenPassesAuthenticationAndRoutes() {
        client.get().uri("/api/residents/123")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.valid("manager-1", List.of("MANAGER")))
                .exchange()
                .expectStatus().isEqualTo(503);
    }

    @Test
    void housekeepingStaffCannotReachNotifications() {
        client.get().uri("/api/notifications")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.valid("hk-1", List.of("HOUSEKEEPING_STAFF")))
                .exchange()
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("$.code").isEqualTo("ACCESS_DENIED");
    }

    @Test
    void managerCanReachNotifications() {
        client.get().uri("/api/notifications")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.valid("manager-1", List.of("MANAGER")))
                .exchange()
                .expectStatus().isEqualTo(503);
    }

    @Test
    void loginIsPublic() {
        client.post().uri("/api/auth/login")
                .exchange()
                .expectStatus().isEqualTo(503);
    }

    @Test
    void livenessProbeIsPublicAndIndependentOfRedis() {
        client.get().uri("/actuator/health/liveness")
                .exchange()
                .expectStatus().isOk();
    }
}
