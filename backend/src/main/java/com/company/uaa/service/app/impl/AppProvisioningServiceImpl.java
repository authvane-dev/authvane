package com.company.uaa.service.app.impl;

import com.company.uaa.config.UaaProperties;
import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.model.AuditTargetType;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.AppMembership;
import com.company.uaa.model.entity.Client;
import com.company.uaa.model.enums.AppMembershipStatus;
import com.company.uaa.model.enums.AppStatus;
import com.company.uaa.model.enums.AuditEventType;
import com.company.uaa.model.enums.ClientStatus;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.repository.AppManagerRepository;
import com.company.uaa.repository.AppMembershipRepository;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.repository.ClientRepository;
import com.company.uaa.service.AuditEventService;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.service.app.SlugValidatorService;
import com.company.uaa.service.client.ConsoleClients;
import com.company.uaa.service.crypto.SigningKeyService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AppProvisioningServiceImpl implements AppProvisioningService {

    private final AppRepository appRepository;
    private final AppManagerRepository appManagerRepository;
    private final AppMembershipRepository appMembershipRepository;
    private final SigningKeyService signingKeyService;
    private final ClientRepository clientRepository;
    private final SlugValidatorService slugValidator;
    private final UaaProperties uaaProperties;
    private final AuditEventService auditEventService;

    @Transactional
    public App createApp(UUID appManagerId, String name, String slug) {
        slugValidator.validate(slug);

        if (appRepository.existsBySlug(slug)) {
            throw new ApiException(ErrorCode.SLUG_TAKEN, "App slug is already taken: " + slug);
        }

        AppManager manager =
                appManagerRepository
                        .findById(appManagerId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND,
                                                "AppManager not found: " + appManagerId));

        try {
            // 1. Create App in ACTIVE status
            App app =
                    App.builder()
                            .name(name)
                            .slug(slug.toLowerCase())
                            .status(AppStatus.ACTIVE)
                            .build();
            App savedApp = appRepository.saveAndFlush(app);

            // 2. Create AppMembership with is_primary_owner = true and ACTIVE status
            AppMembership membership =
                    AppMembership.builder()
                            .app(savedApp)
                            .appManager(manager)
                            .primaryOwner(true)
                            .status(AppMembershipStatus.ACTIVE)
                            .build();
            appMembershipRepository.saveAndFlush(membership);

            // 3. Create active signing key
            signingKeyService.createActiveKey(savedApp.getId());

            // 4. Create built-in UAA Console client
            List<String> origins = new ArrayList<>();
            if (uaaProperties.getConsoleOrigin() != null
                    && !uaaProperties.getConsoleOrigin().isBlank()) {
                origins.add(uaaProperties.getConsoleOrigin().trim());
            }

            Client consoleClient =
                    Client.builder()
                            .app(savedApp)
                            .clientId(ConsoleClients.forApp(savedApp.getSlug()))
                            .name("UAA Console")
                            .clientType(ClientType.PUBLIC)
                            .allowedOrigins(origins)
                            .builtIn(true)
                            .status(ClientStatus.ACTIVE)
                            .build();
            clientRepository.saveAndFlush(consoleClient);

            auditEventService.record(
                    savedApp.getId(),
                    null,
                    AuditEventType.APP_CREATED,
                    AuditTargetType.APP,
                    savedApp.getId(),
                    Map.of("slug", savedApp.getSlug()));

            log.info(
                    "Provisioned new app: id={}, slug={}, primaryOwner={}",
                    savedApp.getId(),
                    savedApp.getSlug(),
                    appManagerId);
            return savedApp;
        } catch (DataIntegrityViolationException ex) {
            log.warn(
                    "Database unique constraint violation while provisioning app slug {}: {}",
                    slug,
                    ex.getMessage());
            throw new ApiException(ErrorCode.SLUG_TAKEN, "App slug is already taken: " + slug);
        }
    }
}
