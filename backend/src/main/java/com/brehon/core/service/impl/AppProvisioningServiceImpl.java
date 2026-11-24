package com.brehon.core.service.impl;

import com.brehon.core.config.BrehonProperties;
import com.brehon.core.controller.ApiException;
import com.brehon.core.controller.ErrorCode;
import com.brehon.core.model.App;
import com.brehon.core.model.AppManager;
import com.brehon.core.model.AppMembership;
import com.brehon.core.model.AppMembershipStatus;
import com.brehon.core.model.AppStatus;
import com.brehon.core.model.AuditEventType;
import com.brehon.core.model.AuditTargetType;
import com.brehon.core.model.Client;
import com.brehon.core.model.ClientStatus;
import com.brehon.core.model.ClientType;
import com.brehon.core.repository.AppManagerRepository;
import com.brehon.core.repository.AppMembershipRepository;
import com.brehon.core.repository.AppRepository;
import com.brehon.core.repository.ClientRepository;
import com.brehon.core.service.AppProvisioningService;
import com.brehon.core.service.AuditEventService;
import com.brehon.core.service.ConsoleClients;
import com.brehon.core.service.SigningKeyService;
import com.brehon.core.service.SlugValidatorService;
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
    private final BrehonProperties brehonProperties;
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

            // 4. Create built-in Brehon Console client
            List<String> origins = new ArrayList<>();
            if (brehonProperties.getConsoleOrigin() != null
                    && !brehonProperties.getConsoleOrigin().isBlank()) {
                origins.add(brehonProperties.getConsoleOrigin().trim());
            }

            Client consoleClient =
                    Client.builder()
                            .app(savedApp)
                            .clientId(ConsoleClients.forApp(savedApp.getSlug()))
                            .name("Brehon Console")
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
