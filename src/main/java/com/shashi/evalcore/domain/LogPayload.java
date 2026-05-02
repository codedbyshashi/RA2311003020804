package com.shashi.evalcore.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

/**
 * Immutable payload that gets serialized and forwarded to the external Logs API.
 * All field names match the required JSON contract exactly.
 */
@Getter
@Builder
public class LogPayload {

    @JsonProperty("stack")
    private final String stack;

    @JsonProperty("level")
    private final String level;

    @JsonProperty("package")
    private final String packageName;

    @JsonProperty("message")
    private final String message;

    /** Attached by TraceLogger — not part of the strict API contract but useful for debugging. */
    @JsonProperty("timestamp")
    private final String timestamp;

    /** Unique per-request identifier for distributed tracing. */
    @JsonProperty("requestId")
    private final String requestId;
}
