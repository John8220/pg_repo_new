package com.pgmanagement.staff.domain;

import com.pgmanagement.common.exception.BusinessException;
import com.pgmanagement.common.exception.ErrorCode;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * One period during which a staff member held a cleaning task or work order.
 * Open while unassignedAt is null. Closed rows are the history.
 */
@Document(collection = "staff_assignments")
public class Assignment {

    @Id
    private String id;

    private String staffId;
    private AssignmentType type;
    private String refId;
    private String assignedBy;
    private Instant assignedAt;
    private Instant unassignedAt;

    protected Assignment() {
        // for Spring Data
    }

    public static Assignment open(String staffId, AssignmentType type, String refId, String actor, Instant now) {
        Assignment assignment = new Assignment();
        assignment.staffId = staffId;
        assignment.type = type;
        assignment.refId = refId;
        assignment.assignedBy = actor;
        assignment.assignedAt = now;
        return assignment;
    }

    public void close(Instant now) {
        if (unassignedAt != null) {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "Assignment is already closed");
        }
        this.unassignedAt = now;
    }

    public boolean isOpen() {
        return unassignedAt == null;
    }

    public String getId() {
        return id;
    }

    public String getStaffId() {
        return staffId;
    }

    public AssignmentType getType() {
        return type;
    }

    public String getRefId() {
        return refId;
    }

    public String getAssignedBy() {
        return assignedBy;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }

    public Instant getUnassignedAt() {
        return unassignedAt;
    }
}
