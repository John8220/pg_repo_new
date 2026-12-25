package com.pgmanagement.notification.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pgmanagement.common.idempotency.InboxProcessor;
import com.pgmanagement.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class NotificationListenerTest {

    @Mock
    private InboxProcessor inbox;
    @Mock
    private NotificationService notifications;

    private NotificationListener listener;

    private void setUp(String opsRecipient) {
        listener = new NotificationListener(new ObjectMapper(), inbox,
                new NotificationTemplates(opsRecipient), notifications);
    }

    @Test
    void knownEventGoesThroughTheInboxUnderThisConsumer() throws Exception {
        setUp("ops@pg.example");
        String event = "{\"eventId\":\"evt-1\",\"eventType\":\"WorkOrderCreated\",\"payload\":"
                + "{\"ticketNo\":\"WO-1\",\"title\":\"Fan\",\"category\":\"AC\",\"priority\":\"LOW\"}}";

        listener.onEvent(event);

        verify(inbox).handleOnce(eq(NotificationListener.CONSUMER), eq("evt-1"), any(Runnable.class));
    }

    @Test
    void eventWithNoNotificationIsIgnored() throws Exception {
        setUp("ops@pg.example");

        listener.onEvent("{\"eventId\":\"evt-2\",\"eventType\":\"PaymentCompleted\",\"payload\":{}}");

        verify(inbox, never()).handleOnce(anyString(), anyString(), any(Runnable.class));
    }

    @Test
    void eventWithoutIdIsRejectedSoItGoesToTheDeadLetterTopic() {
        setUp("ops@pg.example");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> listener.onEvent("{\"eventType\":\"WorkOrderCreated\"}"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
