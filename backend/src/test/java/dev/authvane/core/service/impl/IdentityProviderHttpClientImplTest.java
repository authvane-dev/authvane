package dev.authvane.core.service.impl;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.authvane.core.service.IdentityProviderCommunicationException;
import dev.authvane.core.service.IdentityProviderHttpClient;
import dev.authvane.core.service.OidcDiscoveryDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class IdentityProviderHttpClientImplTest {

    private MockRestServiceServer server;
    private IdentityProviderHttpClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new IdentityProviderHttpClientImpl(builder.build(), new ObjectMapper());
    }

    @Test
    @DisplayName("fetchDiscovery parses all OIDC discovery endpoints")
    void fetchDiscoveryParsesEndpoints() {
        String json =
                """
                {
                  "issuer": "https://idp.example.com",
                  "authorization_endpoint": "https://idp.example.com/authorize",
                  "token_endpoint": "https://idp.example.com/token",
                  "jwks_uri": "https://idp.example.com/jwks",
                  "end_session_endpoint": "https://idp.example.com/logout"
                }
                """;
        server.expect(requestTo("https://idp.example.com/.well-known/openid-configuration"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        OidcDiscoveryDocument doc =
                client.fetchDiscovery("https://idp.example.com/.well-known/openid-configuration");

        assertEquals("https://idp.example.com", doc.issuer());
        assertEquals("https://idp.example.com/authorize", doc.authorizationEndpoint());
        assertEquals("https://idp.example.com/token", doc.tokenEndpoint());
        assertEquals("https://idp.example.com/jwks", doc.jwksUri());
        assertEquals("https://idp.example.com/logout", doc.endSessionEndpoint());
        server.verify();
    }

    @Test
    @DisplayName("fetchJwks returns raw JWKS JSON")
    void fetchJwksReturnsBody() {
        String jwks = "{\"keys\":[{\"kty\":\"RSA\",\"kid\":\"k1\"}]}";
        server.expect(requestTo("https://idp.example.com/jwks"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(jwks, MediaType.APPLICATION_JSON));

        String result = client.fetchJwks("https://idp.example.com/jwks");
        assertEquals(jwks, result);
        server.verify();
    }

    @Test
    @DisplayName("exchangeCode sends form parameters with client_secret_post and returns id_token")
    void exchangeCodeSendsFormFieldsAndReturnsIdToken() {
        server.expect(requestTo("https://idp.example.com/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(
                        content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().string(containsString("grant_type=authorization_code")))
                .andExpect(content().string(containsString("code=auth-code-123")))
                .andExpect(
                        content()
                                .string(
                                        containsString(
                                                "redirect_uri=https%3A%2F%2Fauthvane.example.com%2Fv1%2Fapp%2Fauth%2Ffederated%2Fgoogle%2Fcallback")))
                .andExpect(content().string(containsString("client_id=idp-client")))
                .andExpect(content().string(containsString("client_secret=super-secret-xyz")))
                .andExpect(content().string(containsString("code_verifier=pkce-verifier-abc")))
                .andRespond(
                        withSuccess(
                                "{\"access_token\":\"prov-at\",\"id_token\":\"header.payload.sig\",\"token_type\":\"Bearer\"}",
                                MediaType.APPLICATION_JSON));

        String idToken =
                client.exchangeCode(
                        "https://idp.example.com/token",
                        "auth-code-123",
                        "https://authvane.example.com/v1/app/auth/federated/google/callback",
                        "idp-client",
                        "super-secret-xyz",
                        "pkce-verifier-abc");

        assertEquals("header.payload.sig", idToken);
        server.verify();
    }

    @Test
    @DisplayName(
            "500 response raises IdentityProviderCommunicationException without leaking secrets or body")
    void serverErrorRaisesCommunicationExceptionWithoutLeakingSecrets() {
        server.expect(requestTo("https://idp.example.com/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withServerError().body("sensitive-upstream-body-leak"));

        IdentityProviderCommunicationException ex =
                assertThrows(
                        IdentityProviderCommunicationException.class,
                        () ->
                                client.exchangeCode(
                                        "https://idp.example.com/token",
                                        "secret-code-999",
                                        "https://authvane.example.com/callback",
                                        "idp-client",
                                        "secret-val-999",
                                        "verifier-999"));

        assertFalse(ex.getMessage().contains("secret-code-999"));
        assertFalse(ex.getMessage().contains("secret-val-999"));
        assertFalse(ex.getMessage().contains("verifier-999"));
        assertFalse(ex.getMessage().contains("sensitive-upstream-body-leak"));
        server.verify();
    }

    @Test
    @DisplayName("Token response missing id_token raises IdentityProviderCommunicationException")
    void missingIdTokenRaisesCommunicationException() {
        server.expect(requestTo("https://idp.example.com/token"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(
                        withSuccess(
                                "{\"access_token\":\"only-access-token\"}",
                                MediaType.APPLICATION_JSON));

        IdentityProviderCommunicationException ex =
                assertThrows(
                        IdentityProviderCommunicationException.class,
                        () ->
                                client.exchangeCode(
                                        "https://idp.example.com/token",
                                        "code-1",
                                        "https://authvane.example.com/callback",
                                        "idp-client",
                                        "secret-1",
                                        "verifier-1"));

        assertFalse(ex.getMessage().contains("only-access-token"));
        server.verify();
    }

    @Test
    @DisplayName("Response body exceeding 256 KB raises IdentityProviderCommunicationException")
    void oversizedBodyRaisesCommunicationException() {
        String oversized = "{\"padding\":\"" + "a".repeat(256 * 1024 + 10) + "\"}";
        server.expect(requestTo("https://idp.example.com/jwks"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(oversized, MediaType.APPLICATION_JSON));

        assertThrows(
                IdentityProviderCommunicationException.class,
                () -> client.fetchJwks("https://idp.example.com/jwks"));
        server.verify();
    }
}
