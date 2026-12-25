package com.pgmanagement.notification.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pgmanagement.common.event.EventType;
import com.pgmanagement.common.idempotency.InboxProcessor;
import com.pgmanagement.notification.messaging.NotificationTemplates.Message;
import com.pgmanagement.notification.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Listens to all event topics this service sends email for. Each event runs through the inbox, so a redelivery
 * is skipped. Events with no email attached are ignored.
 */
@Component
public class NotificationListener {

    static final String CONSUMER = "notification-service";

    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);

    private final ObjectMapper mapper;
    private final InboxProcessor inbox;
    private final NotificationTemplates templates;
    private final NotificationService notifications;

    public NotificationListener(ObjectMapper mapper, InboxProcessor inbox, NotificationTemplates templates,
                                NotificationService notifications) {
        this.mapper = mapper;
        this.inbox = inbox;
        this.templates = templates;
        this.notifications = notifications;
    }

    @KafkaListener(
            topics = {EventType.Topics.RESIDENT, EventType.Topics.PAYMENT,
                    EventType.Topics.HOUSEKEEPING, EventType.Topics.WORK_ORDER},
            groupId = "${spring.application.name}")
    public void onEvent(String raw) throws JsonProcessingException {
        JsonNode root = mapper.readTree(raw);
        String eventId = root.path("eventId").asText("");
        if (eventId.isBlank()) {
            throw new IllegalArgumentException("event has no eventId");
        }
        String type = root.path("eventType").asText("");
        var rendered = templates.render(type, root.path("payload"));
        if (rendered.isEmpty()) {
            log.debug("No notification for event {} of type {}", eventId, type);
            return;
        }
        Message message = rendered.get();
        inbox.handleOnce(CONSUMER, eventId, () -> notifications.deliver(eventId, message));
    }
}
