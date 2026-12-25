package com.pgmanagement.gateway.config;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

/**
 * Rate-limit key for RequestRateLimiter. Referenced from application.yml as "#{@clientIpKeyResolver}".
 *
 * Uses the TCP peer address only. X-Forwarded-For is not trusted here, because any client can set it.
 * Behind a load balancer, configure trusted proxies before switching to forwarded addresses.
 */
@Configuration
public class RateLimitConfig {

    @Bean
    KeyResolver clientIpKeyResolver() {
        return exchange -> Mono.just(
                exchange.getRequest().getRemoteAddress() == null
                        ? "unknown"
                        : exchange.getRequest().getRemoteAddress().getAddress().getHostAddress());
    }
}
