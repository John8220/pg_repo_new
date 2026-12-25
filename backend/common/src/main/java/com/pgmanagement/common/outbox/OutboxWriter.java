package com.pgmanagement.common.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pgmanagement.common.event.EventEnvelope;
import com.pgmanagement.common.event.EventType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Writes an event to the outbox. Call it inside the same transaction as the business change.
 * The row is published to Kafka later by the relay (Phase 7).
 */
@Component
public class OutboxWriter {

    private final OutboxRepository outbox;
    private final ObjectMapper objectMapper;
    private final String source;

    public OutboxWriter(OutboxRepository outbox,
                        ObjectMapper objectMapper,
                        @Value("${spring.application.name}") String source) {
        this.outbox = outbox;
        this.objectMapper = objectMapper;
        this.source = source;
    }

    /**
     * @param aggregateId the entity the event is about; also the Kafka message key, so its events stay ordered
     */
    public <T> void write(EventType type, String aggregateId, T payload) {
        EventEnvelope<T> envelope = EventEnvelope.of(type, source, aggregateId, payload);
        try {
            String json = objectMapper.writeValueAsString(envelope);
            outbox.save(OutboxMessage.pending(type, aggregateId, json));
        } catch (JsonProcessingException e) {
            // Fails the surrounding transaction, so the business change is not committed without its event.
            throw new IllegalStateException("Could not serialize event " + type.wireName(), e);
        }
    }
}
