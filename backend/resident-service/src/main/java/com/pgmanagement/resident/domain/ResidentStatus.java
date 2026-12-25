package com.pgmanagement.resident.domain;

/**
 * REGISTERED to CHECKED_IN to CHECKED_OUT. A checked-out resident stays in the register for history and cannot
 * be checked in again; a returning resident is registered as a new record.
 * ASSIGNED is reserved for a future step that holds a bed before check-in, and is not used yet.
 */
public enum ResidentStatus {
    REGISTERED,
    ASSIGNED,
    CHECKED_IN,
    CHECKED_OUT
}
