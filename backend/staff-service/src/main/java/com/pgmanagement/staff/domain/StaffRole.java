package com.pgmanagement.staff.domain;

public enum StaffRole {
    ADMIN,
    MANAGER,
    HOUSEKEEPING_STAFF,
    MAINTENANCE_STAFF;

    /** Only the matching field role can take a piece of work. Admins and managers assign, but do not take jobs. */
    public boolean canTake(AssignmentType type) {
        return switch (type) {
            case HOUSEKEEPING_TASK -> this == HOUSEKEEPING_STAFF;
            case WORK_ORDER -> this == MAINTENANCE_STAFF;
        };
    }
}
