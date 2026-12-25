package com.pgmanagement.workorder.domain;

import com.pgmanagement.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WorkOrderTest {

    private static final Instant T0 = Instant.parse("2026-01-10T09:00:00Z");

    private static WorkOrder open() {
        return WorkOrder.open("WO-20260110-ABC123", "res-1", "room-1", Category.PLUMBING, Priority.HIGH,
                "Leaking tap", "Bathroom tap drips", "manager-1", T0);
    }

    @Test
    void newOrderIsOpenWithAReportedEntryInHistory() {
        WorkOrder order = open();

        assertThat(order.getStatus()).isEqualTo(WorkOrderStatus.OPEN);
        assertThat(order.getHistory()).hasSize(1);
        assertThat(order.getHistory().get(0).status()).isEqualTo(WorkOrderStatus.OPEN);
        assertThat(order.getHistory().get(0).byUserId()).isEqualTo("manager-1");
    }

    @Test
    void fullLifecycleRecordsEveryStepAndCompletionRemarks() {
        WorkOrder order = open();
        order.assign("tech-1", "manager-1", T0.plusSeconds(60));
        order.start("tech-1", T0.plusSeconds(120));
        order.complete("Replaced washer", "tech-1", T0.plusSeconds(3600));
        order.close("manager-1", T0.plusSeconds(7200));

        assertThat(order.getStatus()).isEqualTo(WorkOrderStatus.CLOSED);
        assertThat(order.getTechnicianId()).isEqualTo("tech-1");
        assertThat(order.getCompletionRemarks()).isEqualTo("Replaced washer");
        assertThat(order.getCompletedAt()).isEqualTo(T0.plusSeconds(3600));
        assertThat(order.getHistory()).hasSize(5);
    }

    @Test
    void cannotStartBeforeAssignment() {
        assertThatThrownBy(() -> open().start("tech-1", T0))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void completionRequiresRemarks() {
        WorkOrder order = open();
        order.assign("tech-1", "manager-1", T0);
        order.start("tech-1", T0);

        assertThatThrownBy(() -> order.complete("  ", "tech-1", T0))
                .isInstanceOf(BusinessException.class);
        assertThat(order.getStatus()).isEqualTo(WorkOrderStatus.IN_PROGRESS);
    }

    @Test
    void assignRequiresATechnician() {
        assertThatThrownBy(() -> open().assign(" ", "manager-1", T0))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void cancelIsAllowedOnlyBeforeWorkStarts() {
        WorkOrder order = open();
        order.assign("tech-1", "manager-1", T0);
        order.start("tech-1", T0);

        assertThatThrownBy(() -> order.cancel("duplicate", "manager-1", T0))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void cancelFromOpenNeedsAReason() {
        assertThatThrownBy(() -> open().cancel("", "manager-1", T0))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void closeOnlyAfterCompletion() {
        assertThatThrownBy(() -> open().close("manager-1", T0))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void priorityCanChangeUntilTheOrderFinishes() {
        WorkOrder order = open();
        order.changePriority(Priority.URGENT, "manager-1", T0);
        assertThat(order.getPriority()).isEqualTo(Priority.URGENT);

        order.assign("tech-1", "manager-1", T0);
        order.start("tech-1", T0);
        order.complete("Fixed", "tech-1", T0);

        assertThatThrownBy(() -> order.changePriority(Priority.LOW, "manager-1", T0))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void finishedStatusesAreTerminalForCancellation() {
        assertThat(WorkOrderStatus.COMPLETED.isFinished()).isTrue();
        assertThat(WorkOrderStatus.CLOSED.isFinished()).isTrue();
        assertThat(WorkOrderStatus.CANCELLED.isFinished()).isTrue();
        assertThat(WorkOrderStatus.IN_PROGRESS.isFinished()).isFalse();
    }
}
