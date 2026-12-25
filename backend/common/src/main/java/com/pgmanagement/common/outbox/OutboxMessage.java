package com.pgmanagement.common.outbox;

import com.pgmanagement.common.event.EventType;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * One row in a service's own "outbox" collection. Written in the same MongoDB transaction as the
 * business change, then published to Kafka by a relay. This makes publishing reliable without
 * dual writes. Delivery is at-least-once, so consumers must be idempotent.
 *
 * Index names match infra/mongo/scripts/init-schema.js. Keep them in sync.
 */
@Document(collection = "outbox")
@CompoundIndex(name = "status_createdAt", def = "{'status': 1, 'createdAt': 1}")
public class OutboxMessage {

    @Id
    private String id;
    private String topic;
    /** Kafka message key, which is the aggregateId. */
    private String messageKey;
    private String eventType;
    /** Serialized EventEnvelope as JSON. */
    private String payload;
    private OutboxStatus status = OutboxStatus.PENDING;
    private int attempts;
    private Instant createdAt = Instant.now();
    private Instant sentAt;

    protected OutboxMessage() {
        // for Spring Data
    }

    public static OutboxMessage pending(EventType type, String messageKey, String envelopeJson) {
        OutboxMessage message = new OutboxMessage();
        message.topic = type.topic();
        message.messageKey = messageKey;
        message.eventType = type.wireName();
        message.payload = envelopeJson;
        return message;
    }

    public String getId() {
        return id;
    }

    public String getTopic() {
        return topic;
    }

    public String getMessageKey() {
        return messageKey;
    }

    public String getEventType() {
        return eventType;
    }

    public String getPayload() {
        return payload;
    }

    public OutboxStatus getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public void markSent(Instant at) {
        this.status = OutboxStatus.SENT;
        this.sentAt = at;
    }

    public void recordFailedAttempt(int maxAttempts) {
        this.attempts++;
        if (this.attempts >= maxAttempts) {
            this.status = OutboxStatus.FAILED;
        }
    }
}
