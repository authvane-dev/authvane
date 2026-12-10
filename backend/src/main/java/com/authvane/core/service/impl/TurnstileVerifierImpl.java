package com.authvane.core.service.impl;

import com.authvane.core.service.TurnstileVerifier;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Slf4j
@Service
public class TurnstileVerifierImpl implements TurnstileVerifier {

    private final RestClient turnstileRestClient;

    public TurnstileVerifierImpl(@Qualifier("turnstileRestClient") RestClient turnstileRestClient) {
        this.turnstileRestClient = turnstileRestClient;
    }

    @Override
    public VerificationResult verify(String secretKey, String token, String remoteIp) {
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("secret", secretKey);
        payload.put("response", token);
        if (remoteIp != null && !remoteIp.isBlank()) {
            payload.put("remoteip", remoteIp);
        }
        payload.put("idempotency_key", UUID.randomUUID().toString());

        try {
            SiteverifyResponse response =
                    turnstileRestClient
                            .post()
                            .contentType(MediaType.APPLICATION_JSON)
                            .accept(MediaType.APPLICATION_JSON)
                            .body(payload)
                            .retrieve()
                            .body(SiteverifyResponse.class);
            if (response == null) {
                log.warn("Turnstile siteverify returned an empty response body");
                return VerificationResult.error();
            }
            return VerificationResult.of(
                    response.success(), response.action(), response.errorCodes());
        } catch (RestClientException e) {
            // Never log secretKey or token
            log.warn("Turnstile siteverify request failed: {}", e.getClass().getSimpleName());
            return VerificationResult.error();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SiteverifyResponse(
            boolean success, String action, @JsonProperty("error-codes") List<String> errorCodes) {}
}
