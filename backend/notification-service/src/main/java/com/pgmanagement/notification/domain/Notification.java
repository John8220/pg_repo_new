package com.pgmanagement.notification.domain;

import com.pgmanagement.notification.messaging.NotificationTemplates.Message;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * One email, sent or failed. Matches "notifications" in notification_db.
 * The unique index on eventId and template stops the same event producing the same email twice.
 */
@Document(collection = "notifications")
@CompoundIndex(name = "event_unique", def = "{'eventId': 1, 'template': 1}", unique = true)
public class Notification {

    /** Stored when an event names no address. The schema requires a non-empty recipient. */
    public static final String UNADDRESSED = "unaddressed";

    @Id
    private String id;

    private String eventId;
    private String recipient;
    private String template;
    private String subject;
    private String body;
    private NotificationStatus status;
    private int attempts;
    private String error;
    private Instant createdAt;
    private Instant sentAt;

    protected Notification() {
        // for Spring Data
    }

    public static Notification pending(String eventId, Message message, Instant now) {
        Notification n = new Notification();
        n.eventId = eventId;
        n.recipient = message.recipient() == null ? UNADDRESSED : message.recipient();
        n.template = message.template();
        n.subject = message.subject();
        n.body = message.body();
        n.createdAt = now;
        return n;
    }

    public void markSent(Instant now) {
        this.status = NotificationStatus.SENT;
        this.attempts++;
        this.sentAt = now;
        this.error = null;
    }

    public void markFailed(String reason) {
        this.status = NotificationStatus.FAILED;
        this.attempts++;
        this.error = reason;
    }

    public boolean isUnaddressed() {
        return UNADDRESSED.equals(recipient);
    }

    public String getId() {
        return id;
    }

    public String getEventId() {
        return eventId;
    }

    public String getRecipient() {
        return recipient;
    }

    public String getTemplate() {
        return template;
    }

    public String getSubject() {
        return subject;
    }

    public String getBody() {
        return body;
    }

    public NotificationStatus getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public String getError() {
        return error;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getSentAt() {
        return sentAt;
    }
}
