package com.shashi.evalcore.exception;

/**
 * Wraps failures from the external evaluation APIs (register, auth, logs).
 * Carries the downstream HTTP status so the global handler can propagate it correctly.
 */
public class ExternalApiException extends EvalCoreException {

    private final String targetEndpoint;

    public ExternalApiException(String targetEndpoint, String message, int downstreamStatus) {
        super(String.format("External API call to [%s] failed: %s", targetEndpoint, message), downstreamStatus);
        this.targetEndpoint = targetEndpoint;
    }

    public ExternalApiException(String targetEndpoint, String message, int downstreamStatus, Throwable cause) {
        super(String.format("External API call to [%s] failed: %s", targetEndpoint, message), downstreamStatus, cause);
        this.targetEndpoint = targetEndpoint;
    }

    public String getTargetEndpoint() {
        return targetEndpoint;
    }
}
