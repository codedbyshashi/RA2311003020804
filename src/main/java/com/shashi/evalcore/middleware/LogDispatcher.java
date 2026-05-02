package com.shashi.evalcore.middleware;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shashi.evalcore.config.ExternalApiConfig;
import com.shashi.evalcore.domain.LogPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.UUID;

/**
 * LogDispatcher — sends a structured log payload to the external Logs API.
 *
 * Features:
 *   - Runs on a dedicated thread pool (@Async) so the caller never blocks
 *   - Retries up to MAX_RETRIES times with exponential-ish back-off
 *   - On 401, invalidates the token cache and retries immediately once
 *   - Each dispatch carries a fresh UUID requestId and an ISO-8601 timestamp
 *
 * Author: Kota Shashidhar Reddy | RA2311003020804
 */
@Component
public class LogDispatcher {

    private static final Logger log = LoggerFactory.getLogger(LogDispatcher.class);

    /** Maximum retry attempts for transient network / server errors. */
    private static final int MAX_RETRIES = 2;

    /** Base delay in milliseconds between retries. Doubles on each attempt. */
    private static final long BASE_RETRY_DELAY_MS = 300L;

    private final ExternalApiConfig apiConfig;
    private final TokenVault tokenVault;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Autowired
    public LogDispatcher(ExternalApiConfig apiConfig,
                         TokenVault tokenVault,
                         RestTemplate restTemplate) {
        this.apiConfig    = apiConfig;
        this.tokenVault   = tokenVault;
        this.restTemplate = restTemplate;
        this.objectMapper = new ObjectMapper();
    }

    /**
     * Asynchronously builds and dispatches a LogPayload to the external Logs API.
     * This method returns immediately to the caller; the actual HTTP call happens
     * on the "log-dispatch-*" thread pool defined in AppBeans.
     */
    @Async("logDispatchExecutor")
    public void dispatchAsync(String stack, String level, String packageName, String message) {
        LogPayload payload = LogPayload.builder()
            .stack(stack)
            .level(level)
            .packageName(packageName)
            .message(message)
            .timestamp(Instant.now().toString())
            .requestId(UUID.randomUUID().toString())
            .build();

        sendWithRetry(payload, MAX_RETRIES, false);
    }

    // ── private helpers ────────────────────────────────────────────────────────

    /**
     * Attempts to POST the payload. Retries on transient failures.
     *
     * @param payload        The log payload to send
     * @param retriesLeft    How many more attempts are allowed
     * @param tokenRefreshed Whether we already force-refreshed the token this cycle
     */
    private void sendWithRetry(LogPayload payload, int retriesLeft, boolean tokenRefreshed) {
        try {
            String bearerToken = tokenVault.acquireToken();

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(bearerToken);

            HttpEntity<LogPayload> request = new HttpEntity<>(payload, headers);

            ResponseEntity<String> response = restTemplate.postForEntity(
                apiConfig.fullLogsUrl(),
                request,
                String.class
            );

            log.info("[LogDispatcher] Log accepted. requestId={} status={}",
                payload.getRequestId(), response.getStatusCode());

        } catch (HttpClientErrorException.Unauthorized ex) {
            // Token was rejected — invalidate cache and retry once with fresh token
            if (!tokenRefreshed) {
                log.warn("[LogDispatcher] 401 received — invalidating token cache and retrying. requestId={}",
                    payload.getRequestId());
                tokenVault.invalidate();
                sendWithRetry(payload, retriesLeft, true);
            } else {
                log.error("[LogDispatcher] Still 401 after token refresh. Dropping log. requestId={}",
                    payload.getRequestId());
            }

        } catch (Exception ex) {
            if (retriesLeft > 0) {
                long delayMs = BASE_RETRY_DELAY_MS * (long) Math.pow(2, MAX_RETRIES - retriesLeft);
                log.warn("[LogDispatcher] Dispatch failed ({}). Retrying in {}ms. retriesLeft={} requestId={}",
                    ex.getMessage(), delayMs, retriesLeft, payload.getRequestId());
                sleepQuietly(delayMs);
                sendWithRetry(payload, retriesLeft - 1, tokenRefreshed);
            } else {
                log.error("[LogDispatcher] All retries exhausted. Dropping log. requestId={} error={}",
                    payload.getRequestId(), ex.getMessage());
            }
        }
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }
}
