package dev.authvane.core.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import dev.authvane.core.service.impl.TurnstileVerifierImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class TurnstileVerifierImplTest {

    private static final String SITEVERIFY_URL =
            "https://challenges.cloudflare.com/turnstile/v0/siteverify";

    private MockRestServiceServer server;
    private TurnstileVerifierImpl verifier;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(SITEVERIFY_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        verifier = new TurnstileVerifierImpl(builder.build());
    }

    @Test
    @DisplayName(
            "Sends secret, response, remoteip, and idempotency_key and parses success response")
    void successfulVerification() {
        server.expect(requestTo(SITEVERIFY_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.secret").value("test-secret"))
                .andExpect(jsonPath("$.response").value("test-token"))
                .andExpect(jsonPath("$.remoteip").value("203.0.113.10"))
                .andExpect(jsonPath("$.idempotency_key").isNotEmpty())
                .andRespond(
                        withSuccess(
                                "{\"success\":true,\"action\":\"login\",\"error-codes\":[]}",
                                MediaType.APPLICATION_JSON));

        TurnstileVerifier.VerificationResult result =
                verifier.verify("test-secret", "test-token", "203.0.113.10");

        assertTrue(result.success());
        assertFalse(result.transportError());
        assertEquals("login", result.action());
        assertTrue(result.errorCodes().isEmpty());
        server.verify();
    }

    @Test
    @DisplayName("Parses rejected token response with error codes")
    void rejectedToken() {
        server.expect(requestTo(SITEVERIFY_URL))
                .andRespond(
                        withSuccess(
                                "{\"success\":false,\"error-codes\":[\"invalid-input-response\"]}",
                                MediaType.APPLICATION_JSON));

        TurnstileVerifier.VerificationResult result =
                verifier.verify("test-secret", "bad-token", null);

        assertFalse(result.success());
        assertFalse(result.transportError());
        assertEquals(1, result.errorCodes().size());
        assertEquals("invalid-input-response", result.errorCodes().get(0));
        server.verify();
    }

    @Test
    @DisplayName("Non-2xx response returns transportError=true")
    void non2xxReturnsTransportError() {
        server.expect(requestTo(SITEVERIFY_URL)).andRespond(withServerError());

        TurnstileVerifier.VerificationResult result =
                verifier.verify("test-secret", "test-token", "127.0.0.1");

        assertFalse(result.success());
        assertTrue(result.transportError());
        server.verify();
    }
}
