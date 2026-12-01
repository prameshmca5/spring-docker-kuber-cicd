package com.example.platform.web;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * The one error body every banking service returns:
 * {"status":422,"error":"Unprocessable Entity","message":"...","details":[...],
 *  "path":"/api/v1/accounts/transfer","traceId":"6b0e...","timestamp":"..."}.
 * traceId is the request's trace, so the error can be found in Kibana.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ApiError(int status, String error, String message, List<String> details,
                       String path, String traceId, Instant timestamp) {
}
