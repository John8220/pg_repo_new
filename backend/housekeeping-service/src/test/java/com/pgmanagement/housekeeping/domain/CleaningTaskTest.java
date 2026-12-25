package com.pgmanagement.housekeeping.domain;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CleaningTaskTest {

    private static final Instant NOW = Instant.parse("2026-12-25T04:00:00Z");

    private static CleaningTask open() {
        return CleaningTask.create("room-1", "A101", Priority.HIGH, NOW, "manager-1", NOW);
    }

    private static ErrorCode codeOf(Runnable action) {
        try {
            action.run();
        } catch (BusinessException e) {
            return e.getErrorCode();
        }
        throw new AssertionError("expected a BusinessException");
    }

    @Test
    void fullLifecycleRunsInOrder() {
        CleaningTask task = open();
        task.assign("staff-1");
        task.start(NOW);
        task.complete("Bathroom done", NOW);

        assertThat(task.getStatus()).isEqualTo(CleaningStatus.COMPLETED);
        assertThat(task.getCompletionRemarks()).isEqualTo("Bathroom done");
        assertThat(task.getActiveRoomKey()).isNull();
    }

    @Test
    void cannotStartWithoutAnAssignee() {
        assertThat(codeOf(() -> open().start(NOW))).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
    }

    @Test
    void cannotCompleteBeforeStarting() {
        CleaningTask task = open();
        task.assign("staff-1");

        assertThat(codeOf(() -> task.complete(null, NOW))).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
    }

    @Test
    void finishedTasksCannotBeCancelledOrReassigned() {
        CleaningTask task = open();
        task.assign("staff-1");
        task.start(NOW);
        task.complete(null, NOW);

        assertThat(codeOf(() -> task.cancel("late"))).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
        assertThat(codeOf(() -> task.assign("staff-2"))).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);
    }

    @Test
    void cancellingReleasesTheRoom() {
        CleaningTask task = open();
        task.cancel("guest extended stay");

        assertThat(task.getStatus()).isEqualTo(CleaningStatus.CANCELLED);
        assertThat(task.getActiveRoomKey()).isNull();
    }

    @Test
    void assignRequiresAStaffId() {
        assertThatThrownBy(() -> open().assign(" "))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
