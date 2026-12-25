package com.pgmanagement.workorder.domain;

public enum WorkOrderStatus {
    OPEN,
    ASSIGNED,
    IN_PROGRESS,
    COMPLETED,
    CLOSED,
    CANCELLED;

    /** A finished order can no longer be reassigned, reprioritised, or cancelled. */
    public boolean isFinished() {
        return this == COMPLETED || this == CLOSED || this == CANCELLED;
    }
}
