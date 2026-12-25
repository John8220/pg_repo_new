package com.pgmanagement.common.event;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class EventEnvelopeTest {

    @Test
    void ofFillsEnvelopeFromEventType() {
        EventEnvelope<String> envelope =
                EventEnvelope.of(EventType.RESIDENT_CHECKED_IN, "resident-service", "res-42", "payload");

        assertThat(envelope.eventType()).isEqualTo("ResidentCheckedIn");
        assertThat(envelope.eventVersion()).isEqualTo(EventEnvelope.CURRENT_VERSION);
        assertThat(envelope.source()).isEqualTo("resident-service");
        assertThat(envelope.aggregateId()).isEqualTo("res-42");
        assertThat(envelope.payload()).isEqualTo("payload");
        assertThat(envelope.occurredAt()).isBeforeOrEqualTo(Instant.now());
    }

    @Test
    void eachEnvelopeGetsAUniqueEventId() {
        String first = EventEnvelope.of(EventType.BED_ALLOCATED, "room-service", "bed-1", "x").eventId();
        String second = EventEnvelope.of(EventType.BED_ALLOCATED, "room-service", "bed-1", "x").eventId();

        assertThat(first).isNotEqualTo(second);
        assertThat(UUID.fromString(first)).isNotNull();
    }

    @Test
    void everyEventTypeHasAKnownTopic() {
        for (EventType type : EventType.values()) {
            assertThat(type.topic()).endsWith(".events");
            assertThat(type.wireName()).isNotBlank();
        }
    }
}
