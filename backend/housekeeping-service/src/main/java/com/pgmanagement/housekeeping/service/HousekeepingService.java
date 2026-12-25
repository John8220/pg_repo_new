package com.pgmanagement.housekeeping.service;

import com.pgmanagement.common.event.EventType;
import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.common.outbox.OutboxWriter;
import com.pgmanagement.common.web.PageResponse;
import com.pgmanagement.housekeeping.domain.CleaningStatus;
import com.pgmanagement.housekeeping.domain.CleaningTask;
import com.pgmanagement.housekeeping.domain.CleaningTaskRepository;
import com.pgmanagement.housekeeping.domain.Priority;
import com.pgmanagement.housekeeping.events.HousekeepingEvents;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Cleaning tasks. Staff can start and complete only the tasks assigned to them. Managers and admins can act on any.
 * Staff IDs are the user IDs from the token, until the Staff Service links staff records to accounts.
 */
@Service
public class HousekeepingService {

    public record Report(String from, String to, long pending, long completed, long cancelled,
                         double averageMinutesToComplete, Map<String, Long> completedByStaff) {
    }

    private final CleaningTaskRepository tasks;
    private final OutboxWriter outbox;
    private final MongoTemplate mongo;
    private final Clock clock;

    public HousekeepingService(CleaningTaskRepository tasks, OutboxWriter outbox, MongoTemplate mongo, Clock clock) {
        this.tasks = tasks;
        this.outbox = outbox;
        this.mongo = mongo;
        this.clock = clock;
    }

    /** Creates a task. Refused if the room already has an active one; the unique index covers a race. */
    @Transactional
    public CleaningTask create(String roomId, String roomCode, Priority priority, Instant scheduledFor, String actor) {
        if (tasks.existsByActiveRoomKey(roomId)) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "This room already has an open cleaning task");
        }
        CleaningTask task = CleaningTask.create(roomId, roomCode, priority,
                scheduledFor == null ? clock.instant() : scheduledFor, actor, clock.instant());
        try {
            tasks.insert(task);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.DUPLICATE_RESOURCE, "This room already has an open cleaning task");
        }
        outbox.write(EventType.HOUSEKEEPING_TASK_CREATED, roomId, new HousekeepingEvents.TaskCreated(
                task.getId(), roomId, roomCode, priority, task.getScheduledFor()));
        return task;
    }

    public CleaningTask get(String id) {
        return tasks.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "Cleaning task not found"));
    }

    @Transactional
    public CleaningTask assign(String id, String staffId) {
        CleaningTask task = get(id);
        task.assign(staffId);
        return tasks.save(task);
    }

    @Transactional
    public CleaningTask start(String id, String actor, boolean privileged) {
        CleaningTask task = get(id);
        requireAssignee(task, actor, privileged, "start");
        task.start(clock.instant());
        return tasks.save(task);
    }

    @Transactional
    public CleaningTask complete(String id, String remarks, String actor, boolean privileged) {
        CleaningTask task = get(id);
        requireAssignee(task, actor, privileged, "complete");
        task.complete(remarks, clock.instant());
        return tasks.save(task);
    }

    @Transactional
    public CleaningTask cancel(String id, String reason) {
        CleaningTask task = get(id);
        task.cancel(reason);
        return tasks.save(task);
    }

    public PageResponse<CleaningTask> list(CleaningStatus status, String staffId, String roomId, int page, int size) {
        Criteria criteria = new Criteria();
        if (status != null) {
            criteria = criteria.and("status").is(status);
        }
        if (staffId != null) {
            criteria = criteria.and("assignedStaffId").is(staffId);
        }
        if (roomId != null) {
            criteria = criteria.and("roomId").is(roomId);
        }
        long total = mongo.count(new Query(criteria), CleaningTask.class);
        Query paged = new Query(criteria).with(PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "scheduledFor")));
        return PageResponse.of(mongo.find(paged, CleaningTask.class), page, size, total);
    }

    /** Pending and completed counts for tasks scheduled in [from, to], plus average time from start to completion. */
    public Report report(LocalDate from, LocalDate to) {
        Instant start = from.atStartOfDay(clock.getZone()).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        List<CleaningTask> inRange = tasks.findByScheduledForBetween(start, end);

        long pending = 0;
        long completed = 0;
        long cancelled = 0;
        long minutesTotal = 0;
        long timed = 0;
        Map<String, Long> byStaff = new TreeMap<>();
        for (CleaningTask task : inRange) {
            switch (task.getStatus()) {
                case OPEN, IN_PROGRESS -> pending++;
                case CANCELLED -> cancelled++;
                case COMPLETED -> {
                    completed++;
                    if (task.getAssignedStaffId() != null) {
                        byStaff.merge(task.getAssignedStaffId(), 1L, Long::sum);
                    }
                    if (task.getStartedAt() != null && task.getCompletedAt() != null) {
                        minutesTotal += Duration.between(task.getStartedAt(), task.getCompletedAt()).toMinutes();
                        timed++;
                    }
                }
            }
        }
        double average = timed == 0 ? 0.0 : Math.round(minutesTotal * 10.0 / timed) / 10.0;
        return new Report(from.toString(), to.toString(), pending, completed, cancelled, average, byStaff);
    }

    /** Staff may act only on their own task. Managers and admins (privileged) may act on any. */
    private static void requireAssignee(CleaningTask task, String actor, boolean privileged, String action) {
        if (!privileged && (task.getAssignedStaffId() == null || !task.getAssignedStaffId().equals(actor))) {
            throw new AccessDeniedException("Only the assigned staff member can " + action + " this task");
        }
    }
}
