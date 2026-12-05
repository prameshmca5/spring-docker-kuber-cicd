package com.example.platform.web;

import org.springframework.http.HttpStatus;

import java.util.List;

/** Base of the platform's business exceptions: each carries its HTTP status. */
public abstract class BankingException extends RuntimeException {
    private final HttpStatus status;
    private final List<String> details;

    protected BankingException(HttpStatus status, String message, List<String> details) {
        super(message);
        this.status = status;
        this.details = details == null ? List.of() : List.copyOf(details);
    }

    public HttpStatus status() { return status; }

    public List<String> details() { return details; }

    /** 404. Also used for other customers' data, so ids can't be probed. */
    public static class NotFound extends BankingException {
        public NotFound(String message) { super(HttpStatus.NOT_FOUND, message, null); }
    }

    /** 401: no caller identity (the request didn't pass the gateway's JWT check). */
    public static class Unauthorized extends BankingException {
        public Unauthorized(String message) { super(HttpStatus.UNAUTHORIZED, message, null); }
    }

    /** 403. */
    public static class Forbidden extends BankingException {
        public Forbidden(String message) { super(HttpStatus.FORBIDDEN, message, null); }
    }

    /** 409: duplicates, concurrent changes, idempotency key reuse. */
    public static class Conflict extends BankingException {
        public Conflict(String message) { super(HttpStatus.CONFLICT, message, null); }
    }

    /** 422: valid request that a business rule refuses (limits, fraud, funds); details = the reasons. */
    public static class RuleViolation extends BankingException {
        public RuleViolation(String message, List<String> reasons) { super(HttpStatus.UNPROCESSABLE_ENTITY, message, reasons); }
    }

    /** 503: a service this one depends on is unavailable (circuit open, timeout). */
    public static class DependencyUnavailable extends BankingException {
        public DependencyUnavailable(String message) { super(HttpStatus.SERVICE_UNAVAILABLE, message, null); }
    }
}
