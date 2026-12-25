package com.pgmanagement.common.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Standard wrapper for every Kafka message.
 *
 * eventId is unique per event and is what idempotent consumers use to detect duplicates.
 * aggregateId is also the Kafka message key, which keeps events for one aggregate ordered.
 */
public record EventEnvelope<T>(
        String eventId,
        String eventType,
        int eventVersion,
        Instant occurredAt,
        String source,
        String aggregateId,
        T payload) {

    public static final int CURRENT_VERSION = 1;

    public static <T> EventEnvelope<T> of(EventType type, String source, String aggregateId, T payload) {
        return new EventEnvelope<>(
                UUID.randomUUID().toString(),
                type.wireName(),
                CURRENT_VERSION,
                Instant.now(),
                source,
                aggregateId,
                payload);
    }
}
