package com.pgmanagement.notification.service;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.notification.domain.Notification;
import com.pgmanagement.notification.domain.NotificationRepository;
import com.pgmanagement.notification.domain.NotificationStatus;
import com.pgmanagement.notification.messaging.NotificationTemplates.Message;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.List;

/**
 * Records every email and tries to send it. A send that fails is kept as FAILED so an admin can retry it.
 * A failure is not rethrown: the event is still marked processed, and the failure is visible in the list.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notifications;
    private final JavaMailSender mailSender;
    private final Clock clock;
    private final String from;

    public NotificationService(NotificationRepository notifications, JavaMailSender mailSender, Clock clock,
                               @Value("${pg.notification.from:noreply@pg-management.local}") String from) {
        this.notifications = notifications;
        this.mailSender = mailSender;
        this.clock = clock;
        this.from = from;
    }

    public void deliver(String eventId, Message message) {
        Notification notification = Notification.pending(eventId, message, clock.instant());
        try {
            notifications.insert(notification);
        } catch (DuplicateKeyException e) {
            log.debug("Notification already recorded for event {} / {}", eventId, message.template());
            return;
        }
        send(notification, message);
    }

    /** Sends a FAILED notification again. Refused for one that was already sent. */
    public Notification retry(String id) {
        Notification notification = notifications.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Notification not found"));
        if (notification.getStatus() != NotificationStatus.FAILED) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Only failed notifications can be retried");
        }
        send(notification, new Message(notification.getTemplate(),
                notification.isUnaddressed() ? null : notification.getRecipient(),
                notification.getSubject(), notification.getBody()));
        return notification;
    }

    public List<Notification> recent(NotificationStatus status) {
        return status == null
                ? notifications.findTop50ByOrderByCreatedAtDesc()
                : notifications.findTop50ByStatusOrderByCreatedAtDesc(status);
    }

    private void send(Notification notification, Message message) {
        if (message.recipient() == null || message.recipient().isBlank()) {
            notification.markFailed("No recipient address on the event");
            notifications.save(notification);
            return;
        }
        try {
            SimpleMailMessage mail = new SimpleMailMessage();
            mail.setFrom(from);
            mail.setTo(message.recipient());
            mail.setSubject(message.subject());
            mail.setText(message.body());
            mailSender.send(mail);
            notification.markSent(clock.instant());
        } catch (MailException e) {
            log.warn("Email {} to {} failed: {}", notification.getTemplate(), message.recipient(), e.getMessage());
            notification.markFailed(e.getMessage());
        }
        notifications.save(notification);
    }
}
