package com.pgmanagement.workorder.service;

import com.pgmanagement.common.event.EventType;
import com.pgmanagement.common.outbox.OutboxWriter;
import com.pgmanagement.workorder.domain.Category;
import com.pgmanagement.workorder.domain.Priority;
import com.pgmanagement.workorder.domain.WorkOrder;
import com.pgmanagement.workorder.domain.WorkOrderRepository;
import com.pgmanagement.workorder.events.WorkOrderEvents;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.access.AccessDeniedException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkOrderServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-10T09:00:00Z");

    @Mock
    private WorkOrderRepository orders;
    @Mock
    private OutboxWriter outbox;
    @Mock
    private MongoTemplate mongo;

    private WorkOrderService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Kolkata"));
        service = new WorkOrderService(orders, outbox, mongo, clock);
    }

    private WorkOrder assignedOrder() {
        WorkOrder order = WorkOrder.open("WO-20260110-ABC123", "res-1", "room-1", Category.AC, Priority.MEDIUM,
                "AC not cooling", null, "manager-1", NOW);
        order.assign("tech-1", "manager-1", NOW);
        order.start("tech-1", NOW);
        return order;
    }

    @Test
    void createEmitsWorkOrderCreated() {
        service.create("res-1", "room-1", Category.ELECTRICAL, Priority.HIGH, "Sparking socket", null, "manager-1");

        verify(orders).insert(any(WorkOrder.class));
        verify(outbox).write(eq(EventType.WORK_ORDER_CREATED), any(), any(WorkOrderEvents.Created.class));
    }

    @Test
    void assignedTechnicianCompletesAndTheCompletionIsPublished() {
        when(orders.findById("wo-1")).thenReturn(java.util.Optional.of(assignedOrder()));

        service.complete("wo-1", "Compressor reset", "tech-1", false);

        verify(outbox).write(eq(EventType.WORK_ORDER_COMPLETED), any(), any(WorkOrderEvents.Completed.class));
    }

    @Test
    void otherTechnicianCannotComplete() {
        when(orders.findById("wo-1")).thenReturn(java.util.Optional.of(assignedOrder()));

        assertThatThrownBy(() -> service.complete("wo-1", "Done", "tech-2", false))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void managerCanCompleteAnyOrder() {
        when(orders.findById("wo-1")).thenReturn(java.util.Optional.of(assignedOrder()));

        service.complete("wo-1", "Fixed by vendor", "manager-1", true);

        verify(orders).save(any(WorkOrder.class));
    }

    @Test
    void reportAveragesHoursFromReportToCompletion() {
        WorkOrder order = assignedOrder();
        order.complete("Fixed", "tech-1", NOW.plusSeconds(2 * 3600));
        when(orders.findByCreatedAtBetween(any(), any())).thenReturn(List.of(order));

        WorkOrderService.Report report = service.report(LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 10));

        assertThat(report.total()).isEqualTo(1);
        assertThat(report.byStatus()).containsEntry("COMPLETED", 1L);
        assertThat(report.byCategory()).containsEntry("AC", 1L);
        assertThat(report.averageHoursToComplete()).isEqualTo(2.0);
    }
}
