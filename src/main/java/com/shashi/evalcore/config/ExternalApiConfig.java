package com.shashi.evalcore.config;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

/**
 * Typed configuration for all external API coordinates.
 * Values are injected from application.properties — nothing is hardcoded here.
 */
@Getter
@Configuration
public class ExternalApiConfig {

    @Value("${eval.api.base-url}")
    private String baseUrl;

    @Value("${eval.api.register-endpoint}")
    private String registerEndpoint;

    @Value("${eval.api.auth-endpoint}")
    private String authEndpoint;

    @Value("${eval.api.logs-endpoint}")
    private String logsEndpoint;

    @Value("${candidate.email}")
    private String candidateEmail;

    @Value("${candidate.name}")
    private String candidateName;

    @Value("${candidate.mobile-no}")
    private String candidateMobileNo;

    @Value("${candidate.github-username}")
    private String candidateGithubUsername;

    @Value("${candidate.roll-no}")
    private String candidateRollNo;

    @Value("${candidate.access-code}")
    private String candidateAccessCode;

    /**
     * Pre-stored clientID from a prior /register call.
     * If blank, TokenVault will call /register and print the returned value to the console.
     */
    @Value("${candidate.client-id:}")
    private String storedClientId;

    /**
     * Pre-stored clientSecret from a prior /register call.
     */
    @Value("${candidate.client-secret:}")
    private String storedClientSecret;

    public String fullRegisterUrl() {
        return baseUrl + registerEndpoint;
    }

    public String fullAuthUrl() {
        return baseUrl + authEndpoint;
    }

    public String fullLogsUrl() {
        return baseUrl + logsEndpoint;
    }

    public boolean hasStoredCredentials() {
        return storedClientId != null && !storedClientId.isBlank()
            && !storedClientId.startsWith("PASTE_")
            && storedClientSecret != null && !storedClientSecret.isBlank()
            && !storedClientSecret.startsWith("PASTE_");
    }
}
