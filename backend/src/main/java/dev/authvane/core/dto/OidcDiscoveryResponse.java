package dev.authvane.core.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** OpenID Connect discovery metadata document for an application. */
public record OidcDiscoveryResponse(
        @JsonProperty("issuer") String issuer,
        @JsonProperty("jwks_uri") String jwksUri,
        @JsonProperty("userinfo_endpoint") String userinfoEndpoint,
        @JsonProperty("token_endpoint") String tokenEndpoint,
        @JsonProperty("scopes_supported") List<String> scopesSupported,
        @JsonProperty("claims_supported") List<String> claimsSupported,
        @JsonProperty("subject_types_supported") List<String> subjectTypesSupported,
        @JsonProperty("id_token_signing_alg_values_supported")
                List<String> idTokenSigningAlgValuesSupported) {}
