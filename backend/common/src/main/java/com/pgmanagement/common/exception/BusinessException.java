package com.pgmanagement.common.exception;

/**
 * Expected, business-rule failure. Thrown from services and mapped to a ProblemDetail
 * by {@link GlobalExceptionHandler}. Do not use for unexpected programming errors.
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
