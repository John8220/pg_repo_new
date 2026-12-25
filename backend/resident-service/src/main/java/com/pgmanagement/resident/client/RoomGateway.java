package com.pgmanagement.resident.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.resident.client.RoomClient.ResidentRef;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * The only way the Resident Service calls the Room Service.
 *
 * Failures are sorted into two kinds. A refusal (4xx) is final, so it is never retried. An outage (no answer,
 * 5xx, or open circuit) is retried a few times, because allocate and release are safe to repeat.
 * Both bed operations are idempotent in the Room Service, so a retry after a lost reply cannot double-book.
 */
@Component
public class RoomGateway {

    static final String NAME = "room-service";
    static final int MAX_ATTEMPTS = 3;

    private final RoomClient client;
    private final ObjectMapper objectMapper;
    private final CircuitBreaker breaker;
    private final Retry retry;

    public RoomGateway(RoomClient client, ObjectMapper objectMapper) {
        this.client = client;
        this.objectMapper = objectMapper;

        this.breaker = CircuitBreaker.of(NAME, CircuitBreakerConfig.custom()
                .slidingWindowSize(20)
                .minimumNumberOfCalls(10)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(15))
                // Only outages count against the breaker. A refusal means the service works.
                .recordException(e -> e instanceof RoomUnavailableException)
                .build());

        this.retry = Retry.of(NAME, RetryConfig.custom()
                .maxAttempts(MAX_ATTEMPTS)
                .waitDuration(Duration.ofMillis(200))
                .retryExceptions(RoomUnavailableException.class)
                .build());
    }

    public AllocationReply allocate(String bedId, String residentId) {
        return invoke(() -> client.allocate(bedId, new ResidentRef(residentId)));
    }

    public AllocationReply release(String bedId, String residentId) {
        return invoke(() -> client.release(bedId, new ResidentRef(residentId)));
    }

    private <T> T invoke(Supplier<T> call) {
        Supplier<T> translated = () -> {
            try {
                return call.get();
            } catch (FeignException e) {
                throw translate(e);
            }
        };
        try {
            return breaker.executeSupplier(Retry.decorateSupplier(retry, translated));
        } catch (CallNotPermittedException e) {
            throw new RoomUnavailableException("The room service is not accepting calls right now", e);
        }
    }

    private RuntimeException translate(FeignException e) {
        // status() is -1 when no response arrived (connection refused, timeout).
        if (e.status() == -1 || e.status() >= 500) {
            return new RoomUnavailableException("The room service failed (status " + e.status() + ")", e);
        }
        ErrorCode code = errorCodeFrom(e);
        return new RoomRejectedException(code, messageFrom(e, code));
    }

    /** Reads the "code" the Room Service put in its ProblemDetail. Unknown codes are treated as a failure of ours. */
    private ErrorCode errorCodeFrom(FeignException e) {
        try {
            JsonNode body = objectMapper.readTree(e.contentUTF8());
            String code = body.path("code").asText("");
            for (ErrorCode candidate : ErrorCode.values()) {
                if (candidate.name().equals(code)) {
                    return candidate;
                }
            }
        } catch (Exception ignored) {
            // No readable body. Fall through to the default.
        }
        return ErrorCode.DEPENDENCY_UNAVAILABLE;
    }

    private static String messageFrom(FeignException e, ErrorCode code) {
        return "Room service refused the request: " + code.name();
    }
}
