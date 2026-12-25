package com.pgmanagement.common.idempotency;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InboxProcessorTest {

    @Test
    void firstDeliveryRunsTheSideEffectsAndRecordsTheEvent() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        when(processed.existsById("payment:evt-1")).thenReturn(false);
        InboxProcessor inbox = new InboxProcessor(processed);
        AtomicInteger runs = new AtomicInteger();

        boolean handled = inbox.handleOnce("payment", "evt-1", runs::incrementAndGet);

        assertThat(handled).isTrue();
        assertThat(runs).hasValue(1);
        ArgumentCaptor<ProcessedEvent> recorded = ArgumentCaptor.forClass(ProcessedEvent.class);
        verify(processed).insert(recorded.capture());
        assertThat(recorded.getValue().getEventId()).isEqualTo("payment:evt-1");
    }

    @Test
    void redeliveryIsSkippedWithoutSideEffects() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        when(processed.existsById(anyString())).thenReturn(true);
        InboxProcessor inbox = new InboxProcessor(processed);
        AtomicInteger runs = new AtomicInteger();

        boolean handled = inbox.handleOnce("payment", "evt-1", runs::incrementAndGet);

        assertThat(handled).isFalse();
        assertThat(runs).hasValue(0);
        verify(processed, never()).insert(any(ProcessedEvent.class));
    }

    @Test
    void differentConsumersHandleTheSameEventIndependently() {
        ProcessedEventRepository processed = mock(ProcessedEventRepository.class);
        when(processed.existsById(anyString())).thenReturn(false);
        InboxProcessor inbox = new InboxProcessor(processed);
        AtomicInteger runs = new AtomicInteger();

        inbox.handleOnce("notification", "evt-1", runs::incrementAndGet);
        inbox.handleOnce("payment", "evt-1", runs::incrementAndGet);

        assertThat(runs).hasValue(2);
        verify(processed).existsById("notification:evt-1");
        verify(processed).existsById("payment:evt-1");
    }
}
