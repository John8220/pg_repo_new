package com.pgmanagement.workorder.domain;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * A maintenance complaint. Matches "work_orders" in workorder_db.
 *
 * Lifecycle: OPEN -> ASSIGNED -> IN_PROGRESS -> COMPLETED -> CLOSED. An open or assigned order can be cancelled.
 * Every change is appended to history, so the record shows who did what and when.
 */
@Document(collection = "work_orders")
public class WorkOrder {

    /** One entry in the history. The status is the status after the change. */
    public record HistoryEntry(WorkOrderStatus status, Instant at, String byUserId, String note) {
    }

    @Id
    private String id;

    private String ticketNo;
    private String residentId;
    private String roomId;
    private Category category;
    private Priority priority;
    private String title;
    private String description;
    private WorkOrderStatus status;
    private String technicianId;
    private String completionRemarks;
    private String cancelReason;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant completedAt;
    private List<HistoryEntry> history = new ArrayList<>();

    @Version
    private Long version;

    protected WorkOrder() {
        // for Spring Data
    }

    public static WorkOrder open(String ticketNo, String residentId, String roomId, Category category,
                                 Priority priority, String title, String description, String actor, Instant now) {
        WorkOrder order = new WorkOrder();
        order.ticketNo = ticketNo;
        order.residentId = residentId;
        order.roomId = roomId;
        order.category = category;
        order.priority = priority;
        order.title = title;
        order.description = description;
        order.status = WorkOrderStatus.OPEN;
        order.createdAt = now;
        order.record(WorkOrderStatus.OPEN, actor, "Reported", now);
        return order;
    }

    public void assign(String technician, String actor, Instant now) {
        requireStatus("assign", WorkOrderStatus.OPEN, WorkOrderStatus.ASSIGNED);
        if (technician == null || technician.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "A technician is required");
        }
        this.technicianId = technician;
        this.status = WorkOrderStatus.ASSIGNED;
        record(WorkOrderStatus.ASSIGNED, actor, "Assigned to " + technician, now);
    }

    public void start(String actor, Instant now) {
        requireStatus("start", WorkOrderStatus.ASSIGNED);
        this.status = WorkOrderStatus.IN_PROGRESS;
        record(WorkOrderStatus.IN_PROGRESS, actor, "Work started", now);
    }

    public void complete(String remarks, String actor, Instant now) {
        requireStatus("complete", WorkOrderStatus.IN_PROGRESS);
        if (remarks == null || remarks.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Completion remarks are required");
        }
        this.status = WorkOrderStatus.COMPLETED;
        this.completionRemarks = remarks;
        this.completedAt = now;
        record(WorkOrderStatus.COMPLETED, actor, remarks, now);
    }

    public void close(String actor, Instant now) {
        requireStatus("close", WorkOrderStatus.COMPLETED);
        this.status = WorkOrderStatus.CLOSED;
        record(WorkOrderStatus.CLOSED, actor, "Confirmed by management", now);
    }

    public void cancel(String reason, String actor, Instant now) {
        requireStatus("cancel", WorkOrderStatus.OPEN, WorkOrderStatus.ASSIGNED);
        if (reason == null || reason.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "A reason is required to cancel");
        }
        this.status = WorkOrderStatus.CANCELLED;
        this.cancelReason = reason;
        record(WorkOrderStatus.CANCELLED, actor, reason, now);
    }

    public void changePriority(Priority newPriority, String actor, Instant now) {
        if (status.isFinished()) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                    "Cannot change the priority of a " + status.name().toLowerCase() + " order");
        }
        if (newPriority == this.priority) {
            return;
        }
        String note = "Priority " + this.priority + " to " + newPriority;
        this.priority = newPriority;
        record(status, actor, note, now);
    }

    private void requireStatus(String action, WorkOrderStatus... allowed) {
        for (WorkOrderStatus s : allowed) {
            if (status == s) {
                return;
            }
        }
        throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION,
                "Cannot " + action + " an order that is " + status.name().toLowerCase().replace('_', ' '));
    }

    private void record(WorkOrderStatus stateAfter, String actor, String note, Instant now) {
        this.updatedAt = now;
        this.history.add(new HistoryEntry(stateAfter, now, actor, note));
    }

    public String getId() {
        return id;
    }

    public String getTicketNo() {
        return ticketNo;
    }

    public String getResidentId() {
        return residentId;
    }

    public String getRoomId() {
        return roomId;
    }

    public Category getCategory() {
        return category;
    }

    public Priority getPriority() {
        return priority;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public WorkOrderStatus getStatus() {
        return status;
    }

    public String getTechnicianId() {
        return technicianId;
    }

    public String getCompletionRemarks() {
        return completionRemarks;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public List<HistoryEntry> getHistory() {
        return List.copyOf(history);
    }

    public Long getVersion() {
        return version;
    }
}
