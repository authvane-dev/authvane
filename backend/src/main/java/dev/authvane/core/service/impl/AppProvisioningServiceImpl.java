package dev.authvane.core.service.impl;

import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.controller.ApiException;
import dev.authvane.core.controller.ErrorCode;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppMembership;
import dev.authvane.core.model.AppMembershipStatus;
import dev.authvane.core.model.AppStatus;
import dev.authvane.core.model.AuditEventType;
import dev.authvane.core.model.AuditTargetType;
import dev.authvane.core.model.Client;
import dev.authvane.core.model.ClientStatus;
import dev.authvane.core.model.ClientType;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.AppMembershipRepository;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.repository.ClientRepository;
import dev.authvane.core.service.AppProvisioningService;
import dev.authvane.core.service.AuditEventService;
import dev.authvane.core.service.ConsoleClients;
import dev.authvane.core.service.SigningKeyService;
import dev.authvane.core.service.SlugValidatorService;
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
    private final AuthvaneProperties authvaneProperties;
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

            // 4. Create built-in Authvane Console client
            List<String> origins = new ArrayList<>();
            if (authvaneProperties.getConsoleOrigin() != null
                    && !authvaneProperties.getConsoleOrigin().isBlank()) {
                origins.add(authvaneProperties.getConsoleOrigin().trim());
            }

            Client consoleClient =
                    Client.builder()
                            .app(savedApp)
                            .clientId(ConsoleClients.forApp(savedApp.getSlug()))
                            .name("Authvane Console")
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
