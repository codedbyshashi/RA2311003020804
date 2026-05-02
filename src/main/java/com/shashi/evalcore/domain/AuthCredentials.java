package com.shashi.evalcore.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;

/**
 * Credentials returned by the Register API and used to request auth tokens.
 */
@Getter
@Builder
public class AuthCredentials {

    @JsonProperty("clientID")
    private final String clientId;

    @JsonProperty("clientSecret")
    private final String clientSecret;
}
