package com.company.uaa.service.client.impl;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.enums.ClientStatus;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.repository.ClientRepository;
import com.company.uaa.service.SecureTokenService;
import com.company.uaa.service.client.AuthenticatedClient;
import com.company.uaa.service.client.ClientAuthenticatorService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ClientAuthenticatorServiceImpl implements ClientAuthenticatorService {

    private final ClientRepository clientRepository;
    private final SecureTokenService secureTokenGenerator;

    @Transactional(readOnly = true)
    public AuthenticatedClient authenticate(
            UUID appId,
            String clientIdOrNull,
            String authorizationHeaderOrNull,
            String originHeaderOrNull) {
        if (authorizationHeaderOrNull != null
                && authorizationHeaderOrNull.trim().regionMatches(true, 0, "Basic ", 0, 6)) {
            return authenticateConfidential(appId, authorizationHeaderOrNull);
        }
        return authenticatePublic(appId, clientIdOrNull, originHeaderOrNull);
    }

    @Transactional(readOnly = true)
    public AuthenticatedClient authenticatePublic(
            UUID appId, String clientId, String originHeaderOrNull) {
        if (clientId == null || clientId.isBlank()) {
            throw new ApiException(ErrorCode.INVALID_CLIENT, "Client ID is required");
        }

        Optional<Client> clientOpt = clientRepository.findByClientId(clientId.trim());
        if (clientOpt.isEmpty()) {
            throw new ApiException(ErrorCode.INVALID_CLIENT, "Client not found");
        }

        Client client = clientOpt.get();
        if (!client.getApp().getId().equals(appId)) {
            throw new ApiException(
                    ErrorCode.INVALID_CLIENT, "Client does not belong to application");
        }

        if (client.getStatus() != ClientStatus.ACTIVE) {
            throw new ApiException(ErrorCode.INVALID_CLIENT, "Client is inactive");
        }

        if (client.getClientType() != ClientType.PUBLIC) {
            throw new ApiException(ErrorCode.INVALID_CLIENT, "Client is not a public client");
        }

        // Validate Origin header if present
        if (originHeaderOrNull != null && !originHeaderOrNull.isBlank()) {
            String origin = originHeaderOrNull.trim();
            while (origin.endsWith("/")) {
                origin = origin.substring(0, origin.length() - 1);
            }

            boolean originAllowed =
                    client.getAllowedOrigins() != null
                            && client.getAllowedOrigins().contains(origin);
            if (!originAllowed) {
                throw new ApiException(
                        ErrorCode.ORIGIN_NOT_ALLOWED, "Origin not allowed: " + origin);
            }
        }

        return new AuthenticatedClient(
                client.getId(), client.getClientId(), client.getClientType(), appId);
    }

    @Transactional(readOnly = true)
    public AuthenticatedClient authenticateConfidential(UUID appId, String authorizationHeader) {
        if (authorizationHeader == null
                || !authorizationHeader.trim().regionMatches(true, 0, "Basic ", 0, 6)) {
            throw new ApiException(
                    ErrorCode.INVALID_CLIENT, "Missing or invalid Basic authorization header");
        }

        String base64Credentials = authorizationHeader.trim().substring(6).trim();
        String credentials;
        try {
            credentials =
                    new String(
                            Base64.getDecoder().decode(base64Credentials), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new ApiException(ErrorCode.INVALID_CLIENT, "Invalid Basic auth encoding");
        }

        int colonIndex = credentials.indexOf(':');
        if (colonIndex == -1) {
            throw new ApiException(ErrorCode.INVALID_CLIENT, "Invalid Basic auth format");
        }

        String clientId = credentials.substring(0, colonIndex).trim();
        String clientSecret = credentials.substring(colonIndex + 1);

        Optional<Client> clientOpt = clientRepository.findByClientId(clientId);
        if (clientOpt.isEmpty()) {
            throw new ApiException(ErrorCode.INVALID_CLIENT, "Invalid client credentials");
        }

        Client client = clientOpt.get();
        if (!client.getApp().getId().equals(appId)
                || client.getStatus() != ClientStatus.ACTIVE
                || client.getClientType() != ClientType.CONFIDENTIAL
                || client.getClientSecretHash() == null) {
            throw new ApiException(ErrorCode.INVALID_CLIENT, "Invalid client credentials");
        }

        String computedHash = secureTokenGenerator.sha256Hex(clientSecret);
        byte[] expectedBytes = client.getClientSecretHash().getBytes(StandardCharsets.UTF_8);
        byte[] actualBytes = computedHash.getBytes(StandardCharsets.UTF_8);

        if (!MessageDigest.isEqual(expectedBytes, actualBytes)) {
            throw new ApiException(ErrorCode.INVALID_CLIENT, "Invalid client credentials");
        }

        return new AuthenticatedClient(
                client.getId(), client.getClientId(), client.getClientType(), appId);
    }
}
