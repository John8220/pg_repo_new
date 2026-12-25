package com.pgmanagement.payment.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pgmanagement.common.event.EventType;
import com.pgmanagement.common.idempotency.InboxProcessor;
import com.pgmanagement.payment.events.ResidentEventPayloads;
import com.pgmanagement.payment.service.RentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Turns resident events into rent. Check-in starts the stay and bills the first month; check-out ends it.
 *
 * Each event runs through the inbox, so a redelivery is skipped. An unparseable message fails straight to the
 * dead-letter topic. Any other failure is retried, then dead-lettered.
 */
@Component
public class ResidentEventListener {

    static final String CONSUMER = "payment-service";

    private static final Logger log = LoggerFactory.getLogger(ResidentEventListener.class);

    private final ObjectMapper mapper;
    private final InboxProcessor inbox;
    private final RentService rent;

    public ResidentEventListener(ObjectMapper mapper, InboxProcessor inbox, RentService rent) {
        this.mapper = mapper;
        this.inbox = inbox;
        this.rent = rent;
    }

    @KafkaListener(topics = EventType.Topics.RESIDENT, groupId = "${spring.application.name}")
    public void onResidentEvent(String message) throws JsonProcessingException {
        JsonNode root = mapper.readTree(message);
        String eventId = root.path("eventId").asText("");
        if (eventId.isBlank()) {
            throw new IllegalArgumentException("resident event has no eventId");
        }
        String type = root.path("eventType").asText("");
        JsonNode payload = root.path("payload");

        if (EventType.RESIDENT_CHECKED_IN.wireName().equals(type)) {
            ResidentEventPayloads.CheckedIn event = mapper.treeToValue(payload, ResidentEventPayloads.CheckedIn.class);
            inbox.handleOnce(CONSUMER, eventId, () -> rent.onCheckedIn(event.residentId(), event.checkInDate()));
        } else if (EventType.RESIDENT_CHECKED_OUT.wireName().equals(type)) {
            ResidentEventPayloads.CheckedOut event = mapper.treeToValue(payload, ResidentEventPayloads.CheckedOut.class);
            inbox.handleOnce(CONSUMER, eventId, () -> rent.onCheckedOut(event.residentId(), event.checkOutDate()));
        } else {
            log.debug("Ignoring resident event {} of type {}", eventId, type);
        }
    }
}
