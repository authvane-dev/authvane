package dev.authvane.core.service.impl;

import dev.authvane.core.controller.ApiException;
import dev.authvane.core.controller.ErrorCode;
import dev.authvane.core.dto.*;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AuditEventType;
import dev.authvane.core.model.AuditTargetType;
import dev.authvane.core.model.Client;
import dev.authvane.core.model.ClientStatus;
import dev.authvane.core.model.ClientType;
import dev.authvane.core.model.RevocationReason;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.repository.ClientRepository;
import dev.authvane.core.repository.RefreshTokenRepository;
import dev.authvane.core.service.AllowedOriginsCacheService;
import dev.authvane.core.service.AuditEventService;
import dev.authvane.core.service.ClientIdGeneratorService;
import dev.authvane.core.service.ClientManagementService;
import dev.authvane.core.service.SecureTokenService;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ClientManagementServiceImpl implements ClientManagementService {

    private final AppRepository appRepository;
    private final ClientRepository clientRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final ClientIdGeneratorService clientIdGenerator;
    private final SecureTokenService secureTokenGenerator;
    private final AllowedOriginsCacheService allowedOriginsCache;
    private final AuditEventService auditEventService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PagedResponse<ClientResponse> listClients(UUID appId, Pageable pageable) {
        Page<Client> page = clientRepository.findByAppId(appId, pageable);
        List<ClientResponse> content = page.getContent().stream().map(this::mapToResponse).toList();
        return PagedResponse.of(page, content);
    }

    @Transactional(readOnly = true)
    public ClientResponse getClient(UUID appId, String idOrClientId) {
        Client client = findClient(appId, idOrClientId);
        return mapToResponse(client);
    }

    @Transactional
    public ClientCreatedResponse createClient(
            UUID appId, UUID callerManagerId, CreateClientRequest request) {
        App app =
                appRepository
                        .findById(appId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "Application not found: " + appId));

        String rawSecret = null;
        String secretHash = null;
        List<String> origins = new ArrayList<>();

        if (request.getClientType() == ClientType.CONFIDENTIAL) {
            if (request.getAllowedOrigins() != null && !request.getAllowedOrigins().isEmpty()) {
                throw new ApiException(
                        ErrorCode.VALIDATION_FAILED,
                        "Confidential clients cannot have allowed origins");
            }
            rawSecret = secureTokenGenerator.generate256BitToken();
            secretHash = secureTokenGenerator.sha256Hex(rawSecret);
        } else {
            if (request.getAllowedOrigins() != null) {
                origins =
                        request.getAllowedOrigins().stream()
                                .map(this::normalizeOrigin)
                                .distinct()
                                .toList();
            }
        }

        List<String> redirectUris =
                request.getAllowedRedirectUris() != null
                        ? request.getAllowedRedirectUris().stream().distinct().toList()
                        : new ArrayList<>();

        String clientId = clientIdGenerator.generateUniqueClientId();

        Client client =
                Client.builder()
                        .app(app)
                        .clientId(clientId)
                        .name(request.getName().trim())
                        .clientType(request.getClientType())
                        .clientSecretHash(secretHash)
                        .allowedOrigins(origins)
                        .allowedRedirectUris(redirectUris)
                        .builtIn(false)
                        .status(ClientStatus.ACTIVE)
                        .build();

        Client saved = clientRepository.saveAndFlush(client);
        allowedOriginsCache.evict(appId);

        auditEventService.recordInNewTransaction(
                appId,
                null,
                AuditEventType.CLIENT_CREATED,
                AuditTargetType.CLIENT,
                saved.getId(),
                Map.of(
                        "clientId",
                        saved.getClientId(),
                        "clientType",
                        saved.getClientType().name()));

        log.info(
                "Created client id={}, clientId={}, type={} for app id={}",
                saved.getId(),
                saved.getClientId(),
                saved.getClientType(),
                appId);

        return ClientCreatedResponse.builder()
                .id(saved.getId())
                .appId(appId)
                .clientId(saved.getClientId())
                .name(saved.getName())
                .clientType(saved.getClientType())
                .allowedOrigins(saved.getAllowedOrigins())
                .allowedRedirectUris(saved.getAllowedRedirectUris())
                .builtIn(saved.isBuiltIn())
                .status(saved.getStatus())
                .createdAt(saved.getCreatedAt())
                .clientSecret(rawSecret)
                .build();
    }

    @Transactional
    public ClientResponse updateClient(
            UUID appId, UUID callerManagerId, String idOrClientId, UpdateClientRequest request) {
        Client client = findClient(appId, idOrClientId);

        if (request.getName() != null && !request.getName().isBlank()) {
            client.setName(request.getName().trim());
        }

        if (request.getAllowedOrigins() != null) {
            if (client.isBuiltIn()) {
                throw new ApiException(
                        ErrorCode.BUILT_IN_CLIENT,
                        "Cannot modify allowed origins of built-in client");
            }
            if (client.getClientType() == ClientType.CONFIDENTIAL
                    && !request.getAllowedOrigins().isEmpty()) {
                throw new ApiException(
                        ErrorCode.VALIDATION_FAILED,
                        "Confidential clients cannot have allowed origins");
            }
            List<String> normalized =
                    request.getAllowedOrigins().stream()
                            .map(this::normalizeOrigin)
                            .distinct()
                            .toList();
            client.setAllowedOrigins(normalized);
        }

        if (request.getAllowedRedirectUris() != null) {
            if (client.isBuiltIn()) {
                throw new ApiException(
                        ErrorCode.BUILT_IN_CLIENT,
                        "Cannot modify allowed redirect URIs of built-in client");
            }
            client.setAllowedRedirectUris(
                    request.getAllowedRedirectUris().stream().distinct().toList());
        }

        Client updated = clientRepository.saveAndFlush(client);
        allowedOriginsCache.evict(appId);

        auditEventService.record(
                appId,
                null,
                AuditEventType.CLIENT_UPDATED,
                AuditTargetType.CLIENT,
                client.getId(),
                Map.of("clientId", client.getClientId()));

        log.info(
                "Updated client id={}, clientId={} for app id={}",
                updated.getId(),
                updated.getClientId(),
                appId);
        return mapToResponse(updated);
    }

    @Transactional
    public ClientSecretResponse rotateSecret(
            UUID appId, UUID callerManagerId, String idOrClientId) {
        Client client = findClient(appId, idOrClientId);

        if (client.getClientType() != ClientType.CONFIDENTIAL) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED, "Cannot rotate secret for public client");
        }

        String rawSecret = secureTokenGenerator.generate256BitToken();
        String secretHash = secureTokenGenerator.sha256Hex(rawSecret);

        client.setClientSecretHash(secretHash);
        clientRepository.saveAndFlush(client);

        auditEventService.recordInNewTransaction(
                appId,
                null,
                AuditEventType.CLIENT_SECRET_ROTATED,
                AuditTargetType.CLIENT,
                client.getId(),
                Map.of("clientId", client.getClientId()));

        log.info(
                "Rotated secret for client id={}, clientId={}",
                client.getId(),
                client.getClientId());

        return ClientSecretResponse.builder()
                .id(client.getId())
                .clientId(client.getClientId())
                .clientSecret(rawSecret)
                .name(client.getName())
                .build();
    }

    @Transactional
    public void disableClient(UUID appId, UUID callerManagerId, String idOrClientId) {
        Client client = findClient(appId, idOrClientId);

        if (client.isBuiltIn()) {
            throw new ApiException(ErrorCode.BUILT_IN_CLIENT, "Built-in client cannot be disabled");
        }

        client.setStatus(ClientStatus.INACTIVE);
        clientRepository.saveAndFlush(client);

        // Revoke all refresh tokens for this client
        refreshTokenRepository.revokeByClientId(
                client.getId(), RevocationReason.CLIENT_DISABLED, clock.instant());
        allowedOriginsCache.evict(appId);

        auditEventService.record(
                appId,
                null,
                AuditEventType.CLIENT_DISABLED,
                AuditTargetType.CLIENT,
                client.getId(),
                Map.of("clientId", client.getClientId()));

        log.info(
                "Disabled client id={}, clientId={} for app id={}",
                client.getId(),
                client.getClientId(),
                appId);
    }

    @Transactional
    public void enableClient(UUID appId, UUID callerManagerId, String idOrClientId) {
        Client client = findClient(appId, idOrClientId);

        client.setStatus(ClientStatus.ACTIVE);
        clientRepository.saveAndFlush(client);
        allowedOriginsCache.evict(appId);

        auditEventService.record(
                appId,
                null,
                AuditEventType.CLIENT_ENABLED,
                AuditTargetType.CLIENT,
                client.getId(),
                Map.of("clientId", client.getClientId()));

        log.info(
                "Enabled client id={}, clientId={} for app id={}",
                client.getId(),
                client.getClientId(),
                appId);
    }

    @Transactional
    public void deleteClient(UUID appId, UUID callerManagerId, String idOrClientId) {
        Client client = findClient(appId, idOrClientId);

        if (client.isBuiltIn()) {
            throw new ApiException(ErrorCode.BUILT_IN_CLIENT, "Built-in client cannot be deleted");
        }

        auditEventService.record(
                appId,
                null,
                AuditEventType.CLIENT_DELETED,
                AuditTargetType.CLIENT,
                client.getId(),
                Map.of("clientId", client.getClientId()));

        clientRepository.delete(client);
        allowedOriginsCache.evict(appId);

        log.info(
                "Deleted client id={}, clientId={} from app id={}",
                client.getId(),
                client.getClientId(),
                appId);
    }

    private Client findClient(UUID appId, String idOrClientId) {
        try {
            UUID id = UUID.fromString(idOrClientId);
            Optional<Client> byId = clientRepository.findById(id);
            if (byId.isPresent()) {
                Client c = byId.get();
                if (!c.getApp().getId().equals(appId)) {
                    throw new ApiException(
                            ErrorCode.FORBIDDEN, "Client does not belong to application");
                }
                return c;
            }
        } catch (IllegalArgumentException ignored) {
        }

        Optional<Client> byClientId = clientRepository.findByClientId(idOrClientId);
        if (byClientId.isPresent()) {
            Client c = byClientId.get();
            if (!c.getApp().getId().equals(appId)) {
                throw new ApiException(
                        ErrorCode.FORBIDDEN, "Client does not belong to application");
            }
            return c;
        }

        throw new ApiException(ErrorCode.NOT_FOUND, "Client not found: " + idOrClientId);
    }

    private String normalizeOrigin(String origin) {
        if (origin == null) {
            return "";
        }
        String trimmed = origin.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private ClientResponse mapToResponse(Client client) {
        return ClientResponse.builder()
                .id(client.getId())
                .appId(client.getApp().getId())
                .clientId(client.getClientId())
                .name(client.getName())
                .clientType(client.getClientType())
                .allowedOrigins(client.getAllowedOrigins())
                .allowedRedirectUris(client.getAllowedRedirectUris())
                .builtIn(client.isBuiltIn())
                .status(client.getStatus())
                .createdAt(client.getCreatedAt())
                .updatedAt(client.getUpdatedAt())
                .createdBy(client.getCreatedBy())
                .updatedBy(client.getUpdatedBy())
                .build();
    }
}
