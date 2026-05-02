package com.shashi.evalcore.exception;

/**
 * Root exception for all EvalCore application-level faults.
 * Extend this for domain-specific failure types.
 */
public class EvalCoreException extends RuntimeException {

    private final int httpStatus;

    public EvalCoreException(String message, int httpStatus) {
        super(message);
        this.httpStatus = httpStatus;
    }

    public EvalCoreException(String message, int httpStatus, Throwable cause) {
        super(message, cause);
        this.httpStatus = httpStatus;
    }

    public int getHttpStatus() {
        return httpStatus;
    }
}
