package com.authvane.core.service.impl;

import com.authvane.core.service.IdentityProviderCommunicationException;
import com.authvane.core.service.IdentityProviderHttpClient;
import com.authvane.core.service.OidcDiscoveryDocument;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class IdentityProviderHttpClientImpl implements IdentityProviderHttpClient {

    static final int MAX_RESPONSE_BYTES = 256 * 1024;

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public IdentityProviderHttpClientImpl(
            @Qualifier("identityProviderRestClient") RestClient restClient,
            ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public OidcDiscoveryDocument fetchDiscovery(String discoveryUrl) {
        String body = getWithLimit(discoveryUrl, "discovery document");
        try {
            OidcDiscoveryDocument doc = objectMapper.readValue(body, OidcDiscoveryDocument.class);
            if (doc == null
                    || isBlank(doc.issuer())
                    || isBlank(doc.authorizationEndpoint())
                    || isBlank(doc.tokenEndpoint())
                    || isBlank(doc.jwksUri())) {
                throw new IdentityProviderCommunicationException(
                        "Discovery document is missing required endpoints");
            }
            return doc;
        } catch (IdentityProviderCommunicationException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new IdentityProviderCommunicationException(
                    "Failed to parse discovery document", ex);
        }
    }

    @Override
    public String fetchJwks(String jwksUri) {
        return getWithLimit(jwksUri, "JWKS document");
    }

    @Override
    public String exchangeCode(
            String tokenEndpoint,
            String code,
            String redirectUri,
            String clientId,
            String clientSecret,
            String codeVerifier) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "authorization_code");
        form.add("code", code);
        form.add("redirect_uri", redirectUri);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("code_verifier", codeVerifier);

        String body;
        try {
            body =
                    restClient
                            .post()
                            .uri(tokenEndpoint)
                            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                            .accept(MediaType.APPLICATION_JSON)
                            .body(form)
                            .exchange(
                                    (request, response) ->
                                            readBoundedResponse(response, "token exchange"));
        } catch (IdentityProviderCommunicationException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new IdentityProviderCommunicationException(
                    "Failed to communicate with provider token endpoint", ex);
        }

        try {
            TokenExchangePayload payload =
                    objectMapper.readValue(body, TokenExchangePayload.class);
            if (payload == null || isBlank(payload.idToken())) {
                throw new IdentityProviderCommunicationException(
                        "Provider token response did not include id_token");
            }
            return payload.idToken();
        } catch (IdentityProviderCommunicationException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new IdentityProviderCommunicationException(
                    "Failed to parse provider token response", ex);
        }
    }

    private String getWithLimit(String url, String resourceLabel) {
        try {
            return restClient
                    .get()
                    .uri(url)
                    .accept(MediaType.APPLICATION_JSON)
                    .exchange((request, response) -> readBoundedResponse(response, resourceLabel));
        } catch (IdentityProviderCommunicationException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new IdentityProviderCommunicationException(
                    "Failed to fetch provider " + resourceLabel, ex);
        }
    }

    private String readBoundedResponse(ClientHttpResponse response, String resourceLabel)
            throws IOException {
        var status = response.getStatusCode();
        if (!status.is2xxSuccessful()) {
            throw new IdentityProviderCommunicationException(
                    "Provider returned HTTP " + status.value() + " for " + resourceLabel);
        }

        long contentLength = response.getHeaders().getContentLength();
        if (contentLength > MAX_RESPONSE_BYTES) {
            throw new IdentityProviderCommunicationException(
                    "Provider " + resourceLabel + " exceeded maximum size");
        }

        try (InputStream in = response.getBody()) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(chunk)) != -1) {
                total += read;
                if (total > MAX_RESPONSE_BYTES) {
                    throw new IdentityProviderCommunicationException(
                            "Provider " + resourceLabel + " exceeded maximum size");
                }
                buffer.write(chunk, 0, read);
            }
            return buffer.toString(StandardCharsets.UTF_8);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record TokenExchangePayload(@JsonProperty("id_token") String idToken) {}
}
