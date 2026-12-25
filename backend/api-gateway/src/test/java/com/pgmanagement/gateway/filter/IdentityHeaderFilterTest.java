package com.pgmanagement.gateway.filter;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class IdentityHeaderFilterTest {

    private final IdentityHeaderFilter filter = new IdentityHeaderFilter();

    @Test
    void forwardsIdentityFromTheVerifiedTokenAndDropsClientSuppliedHeaders() {
        JwtAuthenticationToken auth = authenticated("user-7", "ROLE_MANAGER", "ROLE_ADMIN");
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/rooms")
                        .header("X-User-Id", "attacker")
                        .header("X-User-Roles", "ADMIN")
                        .build());

        HttpHeaders forwarded = forward(exchange, auth);

        assertThat(forwarded.getFirst("X-User-Id")).isEqualTo("user-7");
        assertThat(forwarded.getFirst("X-User-Roles")).isEqualTo("MANAGER,ADMIN");
    }

    @Test
    void anonymousRequestsCarryNoIdentityHeaders() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/auth/login")
                        .header("X-User-Id", "attacker")
                        .header("X-User-Roles", "ADMIN")
                        .build());

        HttpHeaders forwarded = forwardAnonymous(exchange);

        assertThat(forwarded.containsKey("X-User-Id")).isFalse();
        assertThat(forwarded.containsKey("X-User-Roles")).isFalse();
    }

    private HttpHeaders forward(MockServerWebExchange exchange, JwtAuthenticationToken auth) {
        AtomicReference<ServerWebExchange> seen = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            seen.set(ex);
            return Mono.empty();
        };
        filter.filter(exchange, chain)
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(auth))
                .block();
        return seen.get().getRequest().getHeaders();
    }

    private HttpHeaders forwardAnonymous(MockServerWebExchange exchange) {
        AtomicReference<ServerWebExchange> seen = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            seen.set(ex);
            return Mono.empty();
        };
        filter.filter(exchange, chain).block();
        return seen.get().getRequest().getHeaders();
    }

    private static JwtAuthenticationToken authenticated(String subject, String... authorities) {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .claim("sub", subject)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(600))
                .build();
        return new JwtAuthenticationToken(jwt,
                List.of(authorities).stream().map(SimpleGrantedAuthority::new).toList());
    }
}
