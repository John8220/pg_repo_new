package com.pgmanagement.housekeeping.domain;

public enum CleaningStatus {
    OPEN,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED;

    /** OPEN and IN_PROGRESS hold the room; the other two have released it. */
    public boolean isActive() {
        return this == OPEN || this == IN_PROGRESS;
    }
}
