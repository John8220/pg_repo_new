package com.pgmanagement.resident.client;

import com.pgmanagement.common.exception.ErrorCode;

/** The Room Service answered and refused the request. Retrying would give the same answer. */
public class RoomRejectedException extends RuntimeException {

    private final ErrorCode errorCode;

    public RoomRejectedException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
