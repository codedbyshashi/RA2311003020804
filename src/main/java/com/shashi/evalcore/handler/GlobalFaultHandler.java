package com.shashi.evalcore.handler;

import com.shashi.evalcore.exception.EvalCoreException;
import com.shashi.evalcore.exception.InvalidLogAttributeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * GlobalFaultHandler — centralised exception-to-response mapping.
 *
 * Keeps controllers clean by intercepting all unhandled exceptions and
 * translating them into consistent JSON error envelopes.
 *
 * Response envelope shape:
 * {
 *   "timestamp": "...",
 *   "status": 400,
 *   "error": "Bad Request",
 *   "detail": "...",
 *   "path": "/api/endpoint"
 * }
 *
 * Author: Kota Shashidhar Reddy | RA2311003020804
 */
@RestControllerAdvice
public class GlobalFaultHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalFaultHandler.class);

    /**
     * Handles validation failures from the log middleware —
     * returns 400 with the specific bad attribute in the response.
     */
    @ExceptionHandler(InvalidLogAttributeException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidLogAttribute(
            InvalidLogAttributeException ex, WebRequest request) {

        log.warn("[GlobalFaultHandler] Invalid log attribute: {}={}", ex.getRejectedAttribute(), ex.getRejectedValue());

        Map<String, Object> errorBody = buildErrorEnvelope(
            400,
            "Invalid Log Attribute",
            ex.getMessage() + " | attribute=" + ex.getRejectedAttribute() + " value=" + ex.getRejectedValue(),
            extractPath(request)
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorBody);
    }

    /**
     * Handles all other EvalCore application-level exceptions.
     * Uses the HTTP status embedded in the exception itself.
     */
    @ExceptionHandler(EvalCoreException.class)
    public ResponseEntity<Map<String, Object>> handleEvalCoreException(
            EvalCoreException ex, WebRequest request) {

        log.error("[GlobalFaultHandler] Application error: status={} message={}", ex.getHttpStatus(), ex.getMessage());

        HttpStatus httpStatus = HttpStatus.resolve(ex.getHttpStatus());
        if (httpStatus == null) httpStatus = HttpStatus.INTERNAL_SERVER_ERROR;

        Map<String, Object> errorBody = buildErrorEnvelope(
            ex.getHttpStatus(),
            httpStatus.getReasonPhrase(),
            ex.getMessage(),
            extractPath(request)
        );
        return ResponseEntity.status(httpStatus).body(errorBody);
    }

    /**
     * Safety net for any unexpected exception that slips through.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpectedException(
            Exception ex, WebRequest request) {

        log.error("[GlobalFaultHandler] Unexpected error caught: {}", ex.getMessage(), ex);

        Map<String, Object> errorBody = buildErrorEnvelope(
            500,
            "Internal Server Error",
            "An unexpected error occurred. Check server logs for details.",
            extractPath(request)
        );
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorBody);
    }

    // ── private helpers ────────────────────────────────────────────────────────

    private Map<String, Object> buildErrorEnvelope(int status, String error, String detail, String path) {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("timestamp", Instant.now().toString());
        envelope.put("status", status);
        envelope.put("error", error);
        envelope.put("detail", detail);
        envelope.put("path", path);
        return envelope;
    }

    private String extractPath(WebRequest request) {
        String description = request.getDescription(false);
        return description.startsWith("uri=") ? description.substring(4) : description;
    }
}
