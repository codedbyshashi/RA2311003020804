package com.shashi.evalcore.middleware;

import com.shashi.evalcore.config.ExternalApiConfig;
import com.shashi.evalcore.exception.ExternalApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * TokenVault — manages the complete auth lifecycle for the evaluation service.
 *
 * Confirmed API contract (verified by live server responses):
 *   Step 1: POST /register  → {email, name, mobileNo, githubUsername, rollNo, accessCode}
 *                           → 201/200: {clientID, clientSecret}  OR  409: already registered
 *   Step 2: POST /auth      → {clientID, clientSecret}
 *                           → 200: {access_token, ...}
 *   Step 3: Bearer <access_token> in Authorization header for POST /logs
 *
 * Smart credential resolution:
 *   - If application.properties has candidate.client-id + candidate.client-secret → skip /register, go straight to /auth
 *   - If not → call /register to obtain them (prints them to console on success)
 *   - If /register returns 409 (already registered) → logs a clear actionable message
 *
 * Token caching:
 *   - Cached in AtomicReference after first successful /auth call
 *   - Invalidated on 401 from /logs → re-authenticates once (no re-registration)
 *   - Thread-safe via double-checked locking in acquireToken()
 *
 * Author: Kota Shashidhar Reddy | RA2311003020804
 */
@Component
public class TokenVault {

    private static final Logger log = LoggerFactory.getLogger(TokenVault.class);

    private final ExternalApiConfig apiConfig;
    private final RestTemplate restTemplate;

    /** Guards the one-time registration attempt per JVM session. */
    private final AtomicBoolean registrationAttempted = new AtomicBoolean(false);

    /**
     * Runtime-resolved credentials.
     * Populated either from application.properties or from a fresh /register call.
     */
    private volatile String activeClientId;
    private volatile String activeClientSecret;

    /** Cached bearer token. Null = not yet authenticated or explicitly invalidated. */
    private final AtomicReference<String> cachedBearerToken = new AtomicReference<>(null);

    @Autowired
    public TokenVault(ExternalApiConfig apiConfig, RestTemplate restTemplate) {
        this.apiConfig    = apiConfig;
        this.restTemplate = restTemplate;
    }

    /**
     * Returns a valid Bearer token.
     *
     * Thread-safe: uses double-checked locking so only one thread does
     * registration + authentication even under concurrent log dispatch.
     * All other threads wait, then reuse the cached result.
     */
    public String acquireToken() {
        String cached = cachedBearerToken.get();
        if (cached != null) {
            return cached;
        }

        synchronized (this) {
            String afterLock = cachedBearerToken.get();
            if (afterLock != null) {
                return afterLock;
            }

            resolveClientCredentials();   // Step 1 — get clientID + clientSecret
            String token = callAuthApi();  // Step 2 — exchange for access_token
            cachedBearerToken.set(token);
            log.info("[TokenVault] ✅ Bearer token cached successfully. Ready for log dispatch.");
            return token;
        }
    }

    /**
     * Clears the cached token so the next acquireToken() call re-authenticates.
     * Triggered by LogDispatcher on 401 from /logs.
     * Does NOT clear credentials — re-registration is never needed after a 401.
     */
    public void invalidate() {
        cachedBearerToken.set(null);
        log.warn("[TokenVault] Token invalidated (401 received). Will re-authenticate on next dispatch.");
    }

    // ── Step 1: Resolve credentials ──────────────────────────────────────────

    /**
     * Populates activeClientId + activeClientSecret via the fastest available path:
     *   Path A (preferred): read from application.properties (no network call)
     *   Path B (fallback):  call POST /register to obtain fresh credentials
     */
    private void resolveClientCredentials() {
        // Path A — credentials already stored in config (fastest, no network)
        if (apiConfig.hasStoredCredentials()) {
            activeClientId     = apiConfig.getStoredClientId();
            activeClientSecret = apiConfig.getStoredClientSecret();
            log.info("[TokenVault] Using stored credentials from application.properties. clientID={}",
                activeClientId);
            return;
        }

        // Path B — call /register (only once per JVM session)
        if (!registrationAttempted.compareAndSet(false, true)) {
            // Another thread already attempted registration
            if (activeClientId == null) {
                throw new ExternalApiException(
                    apiConfig.fullAuthUrl(),
                    "Credentials unavailable: registration failed previously. "
                        + "Add candidate.client-id and candidate.client-secret to application.properties.",
                    400
                );
            }
            return;
        }

        callRegisterApi();
    }

    private void callRegisterApi() {
        String registerUrl = apiConfig.fullRegisterUrl();

        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("email",          apiConfig.getCandidateEmail());
        payload.put("name",           apiConfig.getCandidateName());
        payload.put("mobileNo",       apiConfig.getCandidateMobileNo());
        payload.put("githubUsername", apiConfig.getCandidateGithubUsername());
        payload.put("rollNo",         apiConfig.getCandidateRollNo());
        payload.put("accessCode",     apiConfig.getCandidateAccessCode());

        log.info("[TokenVault] Calling POST /register for candidate credentials...");

        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(
                registerUrl,
                new HttpEntity<>(payload, jsonHeaders()),
                Map.class
            );

            Map<?, ?> body = response.getBody();
            log.debug("[TokenVault] /register response: HTTP {} body={}", response.getStatusCode(), body);

            activeClientId     = extractString(body, "clientID",     "client_id", "clientId");
            activeClientSecret = extractString(body, "clientSecret", "client_secret", "clientsecret");

            if (activeClientId != null && activeClientSecret != null) {
                log.info("[TokenVault] ✅ Registration successful!");
                // Print prominently so the user can save them in application.properties
                log.warn("┌─────────────────────────────────────────────────────────────────┐");
                log.warn("│  SAVE THESE IN application.properties TO SKIP REGISTRATION NEXT  │");
                log.warn("│  candidate.client-id={}",     activeClientId);
                log.warn("│  candidate.client-secret={}",  activeClientSecret);
                log.warn("└─────────────────────────────────────────────────────────────────┘");
            } else {
                log.warn("[TokenVault] /register succeeded but response had no clientID/clientSecret. body={}", body);
            }

        } catch (HttpClientErrorException ex) {
            String responseBody = ex.getResponseBodyAsString();
            log.warn("[TokenVault] /register returned {} — body: {}", ex.getStatusCode(), responseBody);

            if (ex.getStatusCode().value() == 409) {
                // Already registered — credentials were returned in the original call.
                // The user must add them to application.properties manually.
                log.error("═══════════════════════════════════════════════════════════════════");
                log.error("  ACTION REQUIRED: Candidate already registered (409).");
                log.error("  The clientID and clientSecret were returned on first registration.");
                log.error("  Add them to application.properties:");
                log.error("    candidate.client-id=<your-clientID>");
                log.error("    candidate.client-secret=<your-clientSecret>");
                log.error("  Then restart the server.");
                log.error("═══════════════════════════════════════════════════════════════════");
                throw new ExternalApiException(
                    registerUrl,
                    "Already registered (409). Add candidate.client-id and candidate.client-secret "
                        + "to application.properties. See server logs for details.",
                    409,
                    ex
                );
            }

            throw new ExternalApiException(registerUrl, ex.getMessage(), ex.getStatusCode().value(), ex);

        } catch (ExternalApiException rethrow) {
            throw rethrow;
        } catch (Exception ex) {
            throw new ExternalApiException(registerUrl, ex.getMessage(), 503, ex);
        }
    }

    // ── Step 2: Authentication ────────────────────────────────────────────────

    /**
     * POST /auth with {clientID, clientSecret} → returns access_token.
     * Confirmed by the server's own error messages:
     *   {"errors":[{"clientID":"is required"},{"clientSecret":"is required"}]}
     */
    private String callAuthApi() {
        String authUrl = apiConfig.fullAuthUrl();

        if (activeClientId == null || activeClientSecret == null) {
            throw new ExternalApiException(authUrl,
                "Cannot authenticate: clientID or clientSecret is null. "
                    + "Ensure registration succeeded or provide stored credentials in application.properties.",
                400);
        }

        Map<String, String> authPayload = new LinkedHashMap<>();
        authPayload.put("clientID",     activeClientId);
        authPayload.put("clientSecret", activeClientSecret);

        log.info("[TokenVault] POST /auth with clientID={}", activeClientId);

        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(
                authUrl,
                new HttpEntity<>(authPayload, jsonHeaders()),
                Map.class
            );

            Map<?, ?> body = response.getBody();
            log.debug("[TokenVault] /auth response: HTTP {} body={}", response.getStatusCode(), body);

            String token = extractString(body, "access_token", "token", "accessToken");
            if (token == null || token.isBlank()) {
                throw new ExternalApiException(authUrl,
                    "Auth response missing token field. Full body: " + body, 502);
            }

            log.info("[TokenVault] /auth successful. Token length={}.", token.length());
            return token;

        } catch (ExternalApiException rethrow) {
            throw rethrow;
        } catch (Exception ex) {
            throw new ExternalApiException(authUrl, ex.getMessage(), 503, ex);
        }
    }

    // ── Utilities ─────────────────────────────────────────────────────────────

    private String extractString(Map<?, ?> map, String... candidateKeys) {
        if (map == null) return null;
        for (String key : candidateKeys) {
            Object val = map.get(key);
            if (val instanceof String s && !s.isBlank()) {
                return s;
            }
        }
        return null;
    }

    private HttpHeaders jsonHeaders() {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.setAccept(List.of(MediaType.APPLICATION_JSON));
        return h;
    }
}
