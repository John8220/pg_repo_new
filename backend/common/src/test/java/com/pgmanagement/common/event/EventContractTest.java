package com.pgmanagement.common.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Guards the wire contract: names, topics and the envelope shape that consumers in other services depend on. */
class EventContractTest {

    // Same date handling as Spring Boot's ObjectMapper: ISO strings, not numeric arrays.
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    record Sample(String residentId, LocalDate checkInDate) {
    }

    @Test
    void everyEventTypePublishesToAKnownTopic() {
        for (EventType type : EventType.values()) {
            assertThat(EventType.Topics.ALL).as(type.name()).contains(type.topic());
        }
    }

    @Test
    void wireNamesAreUnique() {
        Set<String> names = new HashSet<>();
        for (EventType type : EventType.values()) {
            assertThat(names.add(type.wireName())).as("duplicate wire name " + type.wireName()).isTrue();
        }
    }

    @Test
    void deadLetterTopicNamesAreDerivedFromTheEventTopic() {
        assertThat(EventType.Topics.deadLetterOf("resident.events")).isEqualTo("resident.events.DLT");
    }

    @Test
    void envelopeCarriesTheFieldsConsumersRelyOn() throws Exception {
        var envelope = EventEnvelope.of(EventType.RESIDENT_CHECKED_IN, "resident-service", "res-1",
                new Sample("res-1", LocalDate.of(2026, 1, 10)));

        JsonNode json = mapper.readTree(mapper.writeValueAsString(envelope));

        assertThat(json.fieldNames()).toIterable().containsExactlyInAnyOrder(
                "eventId", "eventType", "eventVersion", "occurredAt", "source", "aggregateId", "payload");
        assertThat(json.get("eventType").asText()).isEqualTo("ResidentCheckedIn");
        assertThat(json.get("eventVersion").asInt()).isEqualTo(EventEnvelope.CURRENT_VERSION);
        assertThat(json.get("aggregateId").asText()).isEqualTo("res-1");
        assertThat(json.get("payload").get("checkInDate").asText()).isEqualTo("2026-01-10");
    }

    @Test
    void everyEventHasAStableWireNameInTheEnvelopeFormat() {
        assertThat(Arrays.stream(EventType.values()).map(EventType::wireName))
                .allMatch(name -> name.matches("[A-Z][A-Za-z]+"));
    }
}
