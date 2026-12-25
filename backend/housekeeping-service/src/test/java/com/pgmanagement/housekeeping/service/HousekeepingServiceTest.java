package com.pgmanagement.housekeeping.service;

import com.pgmanagement.common.event.EventType;
import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.common.outbox.OutboxWriter;
import com.pgmanagement.housekeeping.domain.CleaningStatus;
import com.pgmanagement.housekeeping.domain.CleaningTask;
import com.pgmanagement.housekeeping.domain.CleaningTaskRepository;
import com.pgmanagement.housekeeping.domain.Priority;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.access.AccessDeniedException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HousekeepingServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-25T04:00:00Z");

    private CleaningTaskRepository tasks;
    private OutboxWriter outbox;
    private HousekeepingService service;

    @BeforeEach
    void setUp() {
        tasks = mock(CleaningTaskRepository.class);
        outbox = mock(OutboxWriter.class);
        Clock clock = Clock.fixed(NOW, ZoneId.of("Asia/Kolkata"));
        service = new HousekeepingService(tasks, outbox, mock(MongoTemplate.class), clock);
        when(tasks.insert(any(CleaningTask.class))).thenAnswer(i -> i.getArgument(0));
        when(tasks.save(any(CleaningTask.class))).thenAnswer(i -> i.getArgument(0));
    }

    private static CleaningTask assignedTo(String staff) {
        CleaningTask task = CleaningTask.create("room-1", "A101", Priority.MEDIUM, NOW, "m", NOW);
        task.assign(staff);
        return task;
    }

    @Test
    void creatingATaskPublishesTheEventInTheSameWrite() {
        CleaningTask task = service.create("room-1", "A101", Priority.HIGH, null, "manager-1");

        assertThat(task.getStatus()).isEqualTo(CleaningStatus.OPEN);
        verify(outbox).write(eq(EventType.HOUSEKEEPING_TASK_CREATED), eq("room-1"), any());
    }

    @Test
    void secondActiveTaskForTheRoomIsRefused() {
        when(tasks.existsByActiveRoomKey("room-1")).thenReturn(true);

        assertThatThrownBy(() -> service.create("room-1", "A101", Priority.LOW, null, "m"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_RESOURCE));
        verify(tasks, never()).insert(any(CleaningTask.class));
    }

    @Test
    void staffCanOnlyStartTheirOwnTask() {
        when(tasks.findById("t-1")).thenReturn(Optional.of(assignedTo("staff-1")));

        assertThatThrownBy(() -> service.start("t-1", "staff-2", false))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void assignedStaffMemberCanStartAndComplete() {
        CleaningTask task = assignedTo("staff-1");
        when(tasks.findById("t-1")).thenReturn(Optional.of(task));

        service.start("t-1", "staff-1", false);
        CleaningTask done = service.complete("t-1", "Clean", "staff-1", false);

        assertThat(done.getStatus()).isEqualTo(CleaningStatus.COMPLETED);
    }

    @Test
    void managerCanActOnAnyTask() {
        CleaningTask task = assignedTo("staff-1");
        when(tasks.findById("t-1")).thenReturn(Optional.of(task));

        CleaningTask started = service.start("t-1", "manager-1", true);

        assertThat(started.getStatus()).isEqualTo(CleaningStatus.IN_PROGRESS);
    }

    @Test
    void reportAveragesMinutesFromStartToCompletion() {
        CleaningTask fast = assignedTo("staff-1");
        fast.start(NOW);
        fast.complete(null, NOW.plus(Duration.ofMinutes(20)));
        CleaningTask slow = assignedTo("staff-2");
        slow.start(NOW);
        slow.complete(null, NOW.plus(Duration.ofMinutes(40)));
        CleaningTask cancelled = assignedTo("staff-1");
        cancelled.cancel("n/a");
        when(tasks.findByScheduledForBetween(any(), any())).thenReturn(List.of(fast, slow, cancelled));

        HousekeepingService.Report report = service.report(LocalDate.of(2026, 12, 25), LocalDate.of(2026, 12, 25));

        assertThat(report.completed()).isEqualTo(2);
        assertThat(report.cancelled()).isEqualTo(1);
        assertThat(report.averageMinutesToComplete()).isEqualTo(30.0);
        assertThat(report.completedByStaff()).containsEntry("staff-1", 1L).containsEntry("staff-2", 1L);
    }

    @Test
    void reportCountsTheStatusesOfTasksInRange() {
        CleaningTask pending = assignedTo("staff-1");
        when(tasks.findByScheduledForBetween(any(), any())).thenReturn(List.of(pending));

        HousekeepingService.Report report = service.report(LocalDate.of(2026, 12, 25), LocalDate.of(2026, 12, 25));

        assertThat(report.pending()).isEqualTo(1);
        assertThat(report.completedByStaff()).isEmpty();
        verify(tasks).findByScheduledForBetween(any(), any());
    }
}
