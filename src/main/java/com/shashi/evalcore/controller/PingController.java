package com.shashi.evalcore.controller;

import com.shashi.evalcore.exception.EvalCoreException;
import com.shashi.evalcore.middleware.TraceLogger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * PingController — sample API routes that exercise the logging middleware.
 *
 * Routes:
 *   GET /test     → healthy response
 *   GET /error    → intentional failure simulation
 *   GET /db-check → simulated database connectivity probe
 *
 * Author: Kota Shashidhar Reddy | RA2311003020804
 */
@RestController
public class PingController {

    private final TraceLogger tracer;

    @Autowired
    public PingController(TraceLogger tracer) {
        this.tracer = tracer;
    }

    /**
     * GET /test
     * Simple health-check endpoint — confirms the server is responsive.
     */
    @GetMapping("/test")
    public ResponseEntity<Map<String, Object>> testEndpoint() {
        tracer.log("backend", "info", "controller",
            "GET /test received — health check in progress");

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("status", "UP");
        response.put("message", "EvalCore backend is operational");
        response.put("timestamp", Instant.now().toString());

        tracer.log("backend", "info", "controller",
            "GET /test completed successfully — system healthy");

        return ResponseEntity.ok(response);
    }

    /**
     * GET /error
     * Deliberately triggers a controlled failure to verify that the global
     * fault handler and error-level logging work end-to-end.
     */
    @GetMapping("/error")
    public ResponseEntity<Map<String, Object>> simulateError() {
        tracer.log("backend", "info", "controller",
            "GET /error received — intentional error simulation starting");

        tracer.log("backend", "warn", "service",
            "Simulating a failure condition as requested by test route");

        tracer.log("backend", "error", "handler",
            "Throwing controlled EvalCoreException to test error handling pipeline");

        throw new EvalCoreException(
            "This is a simulated failure — error handling is working correctly.",
            500
        );
    }

    /**
     * GET /db-check
     * Simulates a database connectivity probe with logging at each stage.
     * In production this would issue a SELECT 1 or similar heartbeat query.
     */
    @GetMapping("/db-check")
    public ResponseEntity<Map<String, Object>> databaseConnectivityCheck() {
        tracer.log("backend", "info", "controller",
            "GET /db-check received — initiating database connectivity probe");

        tracer.log("backend", "debug", "db",
            "Acquiring database connection from pool");

        // Simulate a 50ms connection acquisition
        simulateLatency(50);

        tracer.log("backend", "debug", "db",
            "Executing heartbeat query: SELECT 1");

        simulateLatency(30);

        tracer.log("backend", "info", "db",
            "Database responded in ~80ms — connection healthy");

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("dbStatus", "CONNECTED");
        response.put("pingMs", 80);
        response.put("timestamp", Instant.now().toString());

        tracer.log("backend", "info", "controller",
            "GET /db-check completed — database is reachable");

        return ResponseEntity.ok(response);
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private void simulateLatency(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }
}
