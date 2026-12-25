package com.pgmanagement.notification.service;

import com.pgmanagement.notification.domain.Notification;
import com.pgmanagement.notification.domain.NotificationRepository;
import com.pgmanagement.notification.domain.NotificationStatus;
import com.pgmanagement.notification.messaging.NotificationTemplates.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-10T09:00:00Z");

    @Mock
    private NotificationRepository repository;
    @Mock
    private JavaMailSender mailSender;

    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(repository, mailSender,
                Clock.fixed(NOW, ZoneId.of("Asia/Kolkata")), "noreply@pg.example");
    }

    private static Message to(String recipient) {
        return new Message("WORK_ORDER_OPS", recipient, "New work order WO-1", "Leaking tap");
    }

    @Test
    void successfulSendIsRecordedAsSent() {
        service.deliver("evt-1", to("ops@pg.example"));

        verify(mailSender).send(any(SimpleMailMessage.class));
        verify(repository).save(any(Notification.class));
    }

    @Test
    void sendFailureIsRecordedNotRethrown() {
        doThrow(new MailSendException("smtp down")).when(mailSender).send(any(SimpleMailMessage.class));

        service.deliver("evt-2", to("ops@pg.example"));

        verify(repository).save(any(Notification.class));
    }

    @Test
    void missingRecipientIsRecordedWithoutSending() {
        service.deliver("evt-3", to(null));

        verify(mailSender, never()).send(any(SimpleMailMessage.class));
        verify(repository).save(any(Notification.class));
    }

    @Test
    void retryOfASentNotificationIsRefused() {
        Notification sent = Notification.pending("evt-4", to("ops@pg.example"), NOW);
        sent.markSent(NOW);
        when(repository.findById("n-1")).thenReturn(Optional.of(sent));

        assertThatThrownBy(() -> service.retry("n-1"))
                .hasMessageContaining("Only failed");
    }

    @Test
    void retryOfAFailedNotificationSendsItAgain() {
        Notification failed = Notification.pending("evt-5", to("ops@pg.example"), NOW);
        failed.markFailed("smtp down");
        when(repository.findById("n-2")).thenReturn(Optional.of(failed));

        Notification result = service.retry("n-2");

        assertThat(result.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(result.getAttempts()).isEqualTo(2);
    }
}
