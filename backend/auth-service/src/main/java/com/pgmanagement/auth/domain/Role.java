package com.pgmanagement.auth.domain;

/** Roles from the design. Stored as their names, which match the users collection validator. */
public enum Role {
    ADMIN,
    MANAGER,
    HOUSEKEEPING_STAFF,
    MAINTENANCE_STAFF,
    RESIDENT
}
