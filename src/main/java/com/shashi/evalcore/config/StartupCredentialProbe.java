package com.shashi.evalcore.config;

import com.shashi.evalcore.middleware.TokenVault;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * StartupCredentialProbe — runs once immediately after Spring context starts.
 *
 * Purpose: trigger the registration + auth flow on startup so:
 *   1. Any credential issues are surfaced instantly (not on the first user request)
 *   2. If /register succeeds, the clientID/clientSecret are printed clearly in the console
 *   3. The token is pre-warmed so the first log dispatch has zero auth latency
 *
 * Author: Kota Shashidhar Reddy | RA2311003020804
 */
@Component
public class StartupCredentialProbe implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(StartupCredentialProbe.class);

    private final TokenVault tokenVault;
    private final ExternalApiConfig apiConfig;

    @Autowired
    public StartupCredentialProbe(TokenVault tokenVault, ExternalApiConfig apiConfig) {
        this.tokenVault = tokenVault;
        this.apiConfig  = apiConfig;
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info("═══════════════════════════════════════════════════════════");
        log.info("  EvalCore StartupCredentialProbe — verifying auth flow   ");
        log.info("  Base URL  : {}", apiConfig.getBaseUrl());
        log.info("  /register : {}", apiConfig.fullRegisterUrl());
        log.info("  /auth     : {}", apiConfig.fullAuthUrl());
        log.info("  /logs     : {}", apiConfig.fullLogsUrl());
        log.info("  Stored creds available: {}", apiConfig.hasStoredCredentials());
        log.info("═══════════════════════════════════════════════════════════");

        try {
            String token = tokenVault.acquireToken();
            log.info("✅ Auth probe PASSED. Token ready (length={}). Log dispatch is active.", token.length());
        } catch (Exception ex) {
            log.error("❌ Auth probe FAILED: {}", ex.getMessage());
            log.error("   Logs will NOT be dispatched until this is resolved.");
            log.error("   → Check application.properties: candidate.client-id and candidate.client-secret");
        }
    }
}
