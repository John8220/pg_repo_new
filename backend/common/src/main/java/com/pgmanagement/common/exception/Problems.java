package com.pgmanagement.common.exception;

import org.springframework.http.ProblemDetail;

import java.net.URI;
import java.util.Map;
import java.util.UUID;

/**
 * Builds the standard error body. Shared by the MVC exception handler and by Spring Security
 * entry points, so every 401, 403, and 4xx/5xx from a service has the same shape.
 */
public final class Problems {

    public static final String PROBLEM_TYPE_BASE = "https://api.pgmanagement.local/problems/";

    private Problems() {
    }

    public static ProblemDetail of(ErrorCode code, String detail, Map<String, String> errors) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(code.status(), detail);
        problem.setTitle(code.status().getReasonPhrase());
        problem.setType(URI.create(PROBLEM_TYPE_BASE + code.name().toLowerCase().replace('_', '-')));
        problem.setProperty("code", code.name());
        problem.setProperty("traceId", UUID.randomUUID().toString());
        if (errors != null && !errors.isEmpty()) {
            problem.setProperty("errors", errors);
        }
        return problem;
    }
}
