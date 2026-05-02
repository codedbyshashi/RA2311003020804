package com.shashi.evalcore.middleware;

import com.shashi.evalcore.exception.InvalidLogAttributeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * TraceLogger — the single entry point for all structured log emission.
 *
 * Usage:
 *   traceLogger.log("backend", "info", "service", "Processing vehicle schedule");
 *
 * Validates inputs strictly, enriches the payload with a UUID and timestamp,
 * then delegates the actual HTTP dispatch to LogDispatcher (runs async).
 *
 * Author: Kota Shashidhar Reddy | RA2311003020804
 */
@Component
public class TraceLogger {

    private static final Logger localLog = LoggerFactory.getLogger(TraceLogger.class);

    private static final Set<String> ALLOWED_STACKS = Set.of("backend");

    private static final Set<String> ALLOWED_LEVELS = Set.of(
        "debug", "info", "warn", "error", "fatal"
    );

    private static final Set<String> ALLOWED_PACKAGES = Set.of(
        "controller", "service", "repository", "handler",
        "route", "db", "cache", "domain"
    );

    private final LogDispatcher logDispatcher;

    @Autowired
    public TraceLogger(LogDispatcher logDispatcher) {
        this.logDispatcher = logDispatcher;
    }

    /**
     * Primary logging method — the only public API consumers should use.
     *
     * @param stack       Must be "backend"
     * @param level       Must be one of: debug, info, warn, error, fatal
     * @param packageName Must be one of the allowed backend package names
     * @param message     Human-readable description of what happened
     * @throws InvalidLogAttributeException if any value is out of the allowed set
     */
    public void log(String stack, String level, String packageName, String message) {
        validateAttribute("stack", stack, ALLOWED_STACKS);
        validateAttribute("level", level, ALLOWED_LEVELS);
        validateAttribute("package", packageName, ALLOWED_PACKAGES);

        // Echo to local logger so developers see output without waiting for async dispatch
        localLog.info("[TRACE] stack={} level={} package={} | {}", stack, level, packageName, message);

        // Dispatch to external API asynchronously — does not block the caller
        logDispatcher.dispatchAsync(stack, level, packageName, message);
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private void validateAttribute(String attributeName, String value, Set<String> permitted) {
        if (value == null || !permitted.contains(value.toLowerCase())) {
            throw new InvalidLogAttributeException(attributeName, value);
        }
    }
}
