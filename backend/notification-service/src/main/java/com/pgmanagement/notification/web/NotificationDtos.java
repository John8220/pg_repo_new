package com.pgmanagement.notification.web;

import com.pgmanagement.notification.domain.Notification;
import com.pgmanagement.notification.domain.NotificationStatus;

import java.time.Instant;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record NotificationResponse(String id, String eventId, String recipient, String template, String subject,
                                       NotificationStatus status, int attempts, String error,
                                       Instant createdAt, Instant sentAt) {

        public static NotificationResponse from(Notification n) {
            return new NotificationResponse(n.getId(), n.getEventId(), n.getRecipient(), n.getTemplate(),
                    n.getSubject(), n.getStatus(), n.getAttempts(), n.getError(), n.getCreatedAt(), n.getSentAt());
        }
    }
}
