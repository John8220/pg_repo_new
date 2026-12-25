package com.pgmanagement.common.security;

import com.pgmanagement.common.exception.ErrorCode;
import com.pgmanagement.common.exception.Problems;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Handles method-security denials (from @PreAuthorize) thrown inside a controller. Without this,
 * the shared handler's catch-all would turn them into 500s. HIGHEST_PRECEDENCE makes it run first.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SecurityExceptionAdvice {

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        return Problems.of(ErrorCode.ACCESS_DENIED, "You do not have permission for this operation", null);
    }
}
