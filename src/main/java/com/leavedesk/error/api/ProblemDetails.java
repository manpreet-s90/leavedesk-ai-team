package com.leavedesk.error.api;

import org.springframework.http.HttpStatus;

/** RFC 7807 problem-details body shared by MVC and filter-chain error handlers. */
public record ProblemDetails(
        String type,
        String title,
        int status,
        String detail,
        String instance) {

    private static final String DEFAULT_TYPE = "about:blank";

    public static ProblemDetails of(HttpStatus status, String detail, String instance) {
        return new ProblemDetails(
                DEFAULT_TYPE,
                status.getReasonPhrase(),
                status.value(),
                detail,
                instance);
    }
}
