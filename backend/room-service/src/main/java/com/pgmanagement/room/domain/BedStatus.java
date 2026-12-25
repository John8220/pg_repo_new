package com.pgmanagement.room.domain;

/**
 * AVAILABLE and MAINTENANCE are set by staff. OCCUPIED is set only by allocation, so a bed cannot
 * be marked occupied without a resident attached.
 */
public enum BedStatus {
    AVAILABLE,
    OCCUPIED,
    MAINTENANCE
}
