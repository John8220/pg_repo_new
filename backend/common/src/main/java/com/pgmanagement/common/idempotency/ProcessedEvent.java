package com.pgmanagement.common.idempotency;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Records that an event was handled. A consumer inserts this in the same transaction as its
 * side effects, so a redelivered event is detected and skipped. Old records expire after 30 days.
 *
 * The TTL index name matches infra/mongo/scripts/init-schema.js.
 */
@Document(collection = "processed_events")
public class ProcessedEvent {

    private static final long RETENTION_SECONDS = 30L * 24 * 60 * 60;

    @Id
    private String eventId;

    @Indexed(name = "processedAt_ttl", expireAfterSeconds = (int) RETENTION_SECONDS)
    private Instant processedAt = Instant.now();

    protected ProcessedEvent() {
        // for Spring Data
    }

    public ProcessedEvent(String eventId) {
        this.eventId = eventId;
    }

    public String getEventId() {
        return eventId;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
