package com.pgmanagement.housekeeping.domain;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * A cleaning task for one room. Matches "cleaning_tasks" in housekeeping_db.
 *
 * Lifecycle: OPEN -> IN_PROGRESS -> COMPLETED, and OPEN or IN_PROGRESS -> CANCELLED. Completed and cancelled tasks
 * cannot be changed. activeRoomKey holds the room ID only while the task is active, so the sparse unique index
 * "active_room_unique" allows at most one active task per room.
 */
@Document(collection = "cleaning_tasks")
public class CleaningTask {

    @Id
    private String id;

    private String roomId;
    private String roomCode;
    private String assignedStaffId;
    private CleaningStatus status;
    private Priority priority;
    private Instant scheduledFor;
    private String activeRoomKey;
    private String createdBy;
    private Instant createdAt;
    private Instant startedAt;
    private Instant completedAt;
    private String completionRemarks;
    private String cancelReason;

    @Version
    private Long version;

    protected CleaningTask() {
        // for Spring Data
    }

    public static CleaningTask create(String roomId, String roomCode, Priority priority, Instant scheduledFor,
                                      String createdBy, Instant now) {
        CleaningTask task = new CleaningTask();
        task.roomId = roomId;
        task.roomCode = roomCode;
        task.priority = priority;
        task.scheduledFor = scheduledFor;
        task.status = CleaningStatus.OPEN;
        task.activeRoomKey = roomId;
        task.createdBy = createdBy;
        task.createdAt = now;
        return task;
    }

    /** Assigns or reassigns a staff member. Allowed while the task is active. */
    public void assign(String staffId) {
        requireActive("assign");
        if (staffId == null || staffId.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "A staff member is required");
        }
        this.assignedStaffId = staffId;
    }

    public void start(Instant now) {
        if (status != CleaningStatus.OPEN) {
            throw invalid("start", "only an open task can be started");
        }
        if (assignedStaffId == null) {
            throw invalid("start", "assign a staff member before starting");
        }
        this.status = CleaningStatus.IN_PROGRESS;
        this.startedAt = now;
    }

    public void complete(String remarks, Instant now) {
        if (status != CleaningStatus.IN_PROGRESS) {
            throw invalid("complete", "only a task in progress can be completed");
        }
        this.status = CleaningStatus.COMPLETED;
        this.completedAt = now;
        this.completionRemarks = remarks;
        this.activeRoomKey = null;
    }

    public void cancel(String reason) {
        requireActive("cancel");
        this.status = CleaningStatus.CANCELLED;
        this.cancelReason = reason;
        this.activeRoomKey = null;
    }

    private void requireActive(String action) {
        if (!status.isActive()) {
            throw invalid(action, "the task is already " + status.name().toLowerCase().replace('_', ' '));
        }
    }

    private static BusinessException invalid(String action, String reason) {
        return new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Cannot " + action + " this task: " + reason);
    }

    public String getId() {
        return id;
    }

    public String getRoomId() {
        return roomId;
    }

    public String getActiveRoomKey() {
        return activeRoomKey;
    }

    public String getRoomCode() {
        return roomCode;
    }

    public String getAssignedStaffId() {
        return assignedStaffId;
    }

    public CleaningStatus getStatus() {
        return status;
    }

    public Priority getPriority() {
        return priority;
    }

    public Instant getScheduledFor() {
        return scheduledFor;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public String getCompletionRemarks() {
        return completionRemarks;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public Long getVersion() {
        return version;
    }
}
