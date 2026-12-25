package com.pgmanagement.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.stream.Collectors;

/**
 * Converts the verified JWT into trusted headers for downstream services:
 *   X-User-Id     the token subject
 *   X-User-Roles  comma-separated roles without the ROLE_ prefix, for example "ADMIN,MANAGER"
 *
 * Both headers are removed from every incoming request first, so a client cannot forge identity.
 * Services trust these headers only because the gateway is the only route into the network.
 */
@Component
public class IdentityHeaderFilter implements GlobalFilter, Ordered {

    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_ROLES_HEADER = "X-User-Roles";
    private static final String ROLE_PREFIX = "ROLE_";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest stripped = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(USER_ID_HEADER);
                    headers.remove(USER_ROLES_HEADER);
                })
                .build();

        return ReactiveSecurityContextHolder.getContext()
                .map(context -> context.getAuthentication())
                .filter(JwtAuthenticationToken.class::isInstance)
                .cast(JwtAuthenticationToken.class)
                .map(auth -> withIdentity(exchange, stripped, auth))
                .defaultIfEmpty(exchange.mutate().request(stripped).build())
                .flatMap(chain::filter);
    }

    private ServerWebExchange withIdentity(ServerWebExchange exchange, ServerHttpRequest stripped,
                                           JwtAuthenticationToken auth) {
        String userId = auth.getName();
        String roles = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith(ROLE_PREFIX))
                .map(a -> a.substring(ROLE_PREFIX.length()))
                .collect(Collectors.joining(","));

        ServerHttpRequest withIdentity = stripped.mutate()
                .header(USER_ID_HEADER, userId)
                .header(USER_ROLES_HEADER, roles)
                .build();
        return exchange.mutate().request(withIdentity).build();
    }

    /** Runs before routing (which is the last filter) so the headers are set before the request is forwarded. */
    @Override
    public int getOrder() {
        return -1;
    }
}
