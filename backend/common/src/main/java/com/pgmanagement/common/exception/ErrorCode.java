package com.pgmanagement.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Stable, machine-readable error codes returned in every ProblemDetail's "code" property.
 * Clients branch on these codes, never on message text.
 */
public enum ErrorCode {

    VALIDATION_FAILED(HttpStatus.BAD_REQUEST),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    ACCESS_DENIED(HttpStatus.FORBIDDEN),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND),
    DUPLICATE_RESOURCE(HttpStatus.CONFLICT),
    CONCURRENT_MODIFICATION(HttpStatus.CONFLICT),
    INVALID_STATE_TRANSITION(HttpStatus.CONFLICT),
    BED_ALREADY_ALLOCATED(HttpStatus.CONFLICT),
    RESIDENT_ALREADY_HAS_BED(HttpStatus.CONFLICT),
    ATTENDANCE_ALREADY_MARKED(HttpStatus.CONFLICT),
    RENT_ALREADY_GENERATED(HttpStatus.CONFLICT),
    DEPENDENCY_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
