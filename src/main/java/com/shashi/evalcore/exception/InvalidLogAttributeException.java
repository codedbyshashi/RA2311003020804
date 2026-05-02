package com.shashi.evalcore.exception;

/**
 * Thrown when a caller provides a log level, stack, or package name
 * that is not in the permitted set. Caught at the middleware layer so
 * invalid log attempts don't silently corrupt the external Logs API.
 */
public class InvalidLogAttributeException extends EvalCoreException {

    private final String rejectedAttribute;
    private final String rejectedValue;

    public InvalidLogAttributeException(String attribute, String value) {
        super(
            String.format("Log attribute '%s' has invalid value: '%s'", attribute, value),
            400
        );
        this.rejectedAttribute = attribute;
        this.rejectedValue = value;
    }

    public String getRejectedAttribute() {
        return rejectedAttribute;
    }

    public String getRejectedValue() {
        return rejectedValue;
    }
}
