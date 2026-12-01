package com.example.platform.web;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

/**
 * Turns exceptions into {@link ApiError} for every service that uses the
 * platform. Lowest precedence, so a service's own handler can still win.
 */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class PlatformExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(PlatformExceptionHandler.class);

    @ExceptionHandler(BankingException.class)
    public ResponseEntity<ApiError> banking(BankingException ex, HttpServletRequest request) {
        return body(ex.status(), ex.getMessage(), ex.details(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> invalid(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<String> details = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage).sorted().toList();
        return body(HttpStatus.BAD_REQUEST, String.join("; ", details), details, request);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiError> unreadable(Exception ex, HttpServletRequest request) {
        return body(HttpStatus.BAD_REQUEST, "Malformed request", List.of(), request);
    }

    /** Missing X-User-Id / X-User-Role: not signed in through the gateway. */
    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiError> missingHeader(MissingRequestHeaderException ex, HttpServletRequest request) {
        if (ex.getHeaderName().startsWith("X-User-")) {
            return body(HttpStatus.UNAUTHORIZED, "Sign in required", List.of(), request);
        }
        return body(HttpStatus.BAD_REQUEST, "Missing header " + ex.getHeaderName(), List.of(), request);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiError> status(ResponseStatusException ex, HttpServletRequest request) {
        return body(HttpStatus.valueOf(ex.getStatusCode().value()), String.valueOf(ex.getReason()), List.of(), request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> unexpected(Exception ex, HttpServletRequest request) {
        // Spring's own request errors (no handler → 404, wrong method → 405,
        // wrong content type → 415, ...) carry their status: keep it instead
        // of reporting a 500.
        if (ex instanceof org.springframework.web.ErrorResponse er) {
            HttpStatus status = HttpStatus.valueOf(er.getStatusCode().value());
            String detail = er.getBody().getDetail();
            return body(status, detail == null ? status.getReasonPhrase() : detail, List.of(), request);
        }
        if (isDependencyFailure(ex)) {
            log.warn("Dependency unavailable on {} {}: {}", request.getMethod(), request.getRequestURI(), ex.toString());
            return body(HttpStatus.SERVICE_UNAVAILABLE, "A service this request needs is unavailable. Please try again shortly.", List.of(), request);
        }
        log.error("Unexpected error on {} {}", request.getMethod(), request.getRequestURI(), ex);
        return body(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error. Quote the trace id when reporting it.", List.of(), request);
    }

    /** Circuit open, time limit, connection failure in a Feign call (no compile-time dependency on them). */
    static boolean isDependencyFailure(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            String name = t.getClass().getSimpleName();
            if (name.equals("CallNotPermittedException") || name.equals("NoFallbackAvailableException")
                    || name.equals("RetryableException") || name.equals("TimeoutException")) {
                return true;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }

    static ResponseEntity<ApiError> body(HttpStatus status, String message, List<String> details, HttpServletRequest request) {
        return ResponseEntity.status(status).body(new ApiError(status.value(), status.getReasonPhrase(), message, details,
                request.getRequestURI(), MDC.get("traceId"), Instant.now()));
    }
}
