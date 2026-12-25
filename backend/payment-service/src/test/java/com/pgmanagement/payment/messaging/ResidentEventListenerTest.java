package com.pgmanagement.payment.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pgmanagement.common.idempotency.InboxProcessor;
import com.pgmanagement.payment.service.RentService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ResidentEventListenerTest {

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private final InboxProcessor inbox = mock(InboxProcessor.class);
    private final RentService rent = mock(RentService.class);
    private final ResidentEventListener listener = new ResidentEventListener(mapper, inbox, rent);

    private static String checkedIn(String eventId) {
        return """
                {"eventId":"%s","eventType":"ResidentCheckedIn","eventVersion":1,"source":"resident-service",
                 "aggregateId":"res-1",
                 "payload":{"residentId":"res-1","fullName":"Asha Rao","roomId":"room-1","bedId":"bed-1",
                            "allocationId":"alloc-1","checkInDate":"2026-12-20"}}
                """.formatted(eventId);
    }

    @Test
    void checkInIsHandledOnceThroughTheInbox() throws Exception {
        when(inbox.handleOnce(anyString(), anyString(), any())).thenAnswer(invocation -> {
            ((Runnable) invocation.getArgument(2)).run();
            return true;
        });

        listener.onResidentEvent(checkedIn("evt-1"));

        verify(inbox).handleOnce(eq("payment-service"), eq("evt-1"), any());
        verify(rent).onCheckedIn("res-1", LocalDate.of(2026, 12, 20));
    }

    @Test
    void checkOutEndsTheStay() throws Exception {
        String message = """
                {"eventId":"evt-2","eventType":"ResidentCheckedOut","eventVersion":1,
                 "payload":{"residentId":"res-1","roomId":"room-1","bedId":"bed-1","checkOutDate":"2027-01-10"}}
                """;
        when(inbox.handleOnce(anyString(), anyString(), any())).thenAnswer(invocation -> {
            ((Runnable) invocation.getArgument(2)).run();
            return true;
        });

        listener.onResidentEvent(message);

        verify(rent).onCheckedOut("res-1", LocalDate.of(2027, 1, 10));
    }

    @Test
    void otherEventTypesAreIgnored() throws Exception {
        listener.onResidentEvent("{\"eventId\":\"evt-3\",\"eventType\":\"SomethingElse\",\"payload\":{}}");

        verify(inbox, never()).handleOnce(anyString(), anyString(), any());
        verify(rent, never()).onCheckedIn(anyString(), any());
    }

    @Test
    void messageWithoutAnEventIdIsRejected() {
        assertThatThrownBy(() -> listener.onResidentEvent("{\"eventType\":\"ResidentCheckedIn\",\"payload\":{}}"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(inbox, never()).handleOnce(anyString(), anyString(), any());
    }

    @Test
    void malformedJsonFailsWithoutRetry() {
        assertThatThrownBy(() -> listener.onResidentEvent("not json"))
                .isInstanceOf(JsonProcessingException.class);
    }
}
