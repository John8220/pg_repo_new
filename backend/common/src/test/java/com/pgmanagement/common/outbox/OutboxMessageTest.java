package com.pgmanagement.common.outbox;

import com.pgmanagement.common.event.EventType;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class OutboxMessageTest {

    @Test
    void newMessageIsPendingAndRoutedToTheEventTopic() {
        OutboxMessage message = OutboxMessage.pending(EventType.RENT_GENERATED, "inv-7", "{\"eventId\":\"e1\"}");

        assertThat(message.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(message.getTopic()).isEqualTo("payment.events");
        assertThat(message.getEventType()).isEqualTo("RentGenerated");
        assertThat(message.getMessageKey()).isEqualTo("inv-7");
    }

    @Test
    void markSentRecordsTheTime() {
        OutboxMessage message = OutboxMessage.pending(EventType.BED_RELEASED, "bed-1", "{}");
        Instant now = Instant.parse("2026-12-25T10:00:00Z");

        message.markSent(now);

        assertThat(message.getStatus()).isEqualTo(OutboxStatus.SENT);
        assertThat(message.getSentAt()).isEqualTo(now);
    }

    @Test
    void repeatedFailuresEventuallyMarkTheMessageFailed() {
        OutboxMessage message = OutboxMessage.pending(EventType.BED_RELEASED, "bed-1", "{}");

        message.recordFailedAttempt(3);
        message.recordFailedAttempt(3);
        assertThat(message.getStatus()).isEqualTo(OutboxStatus.PENDING);

        message.recordFailedAttempt(3);
        assertThat(message.getStatus()).isEqualTo(OutboxStatus.FAILED);
        assertThat(message.getAttempts()).isEqualTo(3);
    }
}
