package com.authvane.core.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.AuditEvent;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.BuiltInRoles;
import com.authvane.core.model.Client;
import com.authvane.core.model.MailOutboxMessage;
import com.authvane.core.model.MfaPolicy;
import com.authvane.core.model.Role;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.User;
import com.authvane.core.model.UserRole;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.AuditEventRepository;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.MailOutboxRepository;
import com.authvane.core.repository.RoleRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.repository.UserRoleRepository;
import com.authvane.core.service.AccessTokenIssuerService;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.MfaFactorService;
import com.authvane.core.service.MfaOwner;
import com.authvane.core.service.TenantProvisioningService;
import com.authvane.core.service.TotpParameters;
import com.authvane.core.service.TotpService;
import com.authvane.core.service.support.Base32;
import com.authvane.core.support.IntegrationTest;
import com.authvane.core.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class MfaResetTest {

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        public MutableClock mutableClock() {
            return new MutableClock(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private MutableClock clock;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private ClientRepository clientRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private AccessTokenIssuerService accessTokenIssuerService;
    @Autowired private MfaFactorService mfaFactorService;
    @Autowired private TotpService totpService;
    @Autowired private MailOutboxRepository mailOutboxRepository;
    @Autowired private AuditEventRepository auditEventRepository;

    @BeforeEach
    void resetClock() {
        clock.setInstant(Instant.now().truncatedTo(ChronoUnit.SECONDS));
    }

    @Test
    void tenantManagerAndAppManagerResetUserMfaAndExposeMfaEnabled() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppManager appManager =
                appManagerRepository.saveAndFlush(
                        AppManager.builder()
                                .email("rst-mgr-" + suffix + "@example.com")
                                .firstName("App")
                                .lastName("Manager")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        App app =
                appProvisioningService.createApp(appManager.getId(), "Reset App", "rst-" + suffix);
        Tenant tenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "rst-t-" + suffix, "Reset Tenant", false);
        Client consoleClient =
                clientRepository
                        .findByAppIdAndClientId(app.getId(), "console_" + app.getSlug())
                        .orElseThrow();

        User tm =
                userRepository.saveAndFlush(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("rst-tm-" + suffix + "@example.com")
                                .firstName("Tenant")
                                .lastName("Manager")
                                .status(UserStatus.ACTIVE)
                                .build());
        Role tmRole =
                roleRepository
                        .findByTenantIdAndName(tenant.getId(), BuiltInRoles.TENANT_MANAGER)
                        .orElseThrow();
        userRoleRepository.saveAndFlush(new UserRole(tm, tmRole, tenant));

        User regularUser =
                userRepository.saveAndFlush(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("rst-user-" + suffix + "@example.com")
                                .firstName("End")
                                .lastName("User")
                                .status(UserStatus.ACTIVE)
                                .build());

        // Enable MFA for regularUser and tm
        enableMfa(app.getId(), regularUser.getId());
        enableMfa(app.getId(), tm.getId());

        String tmToken =
                accessTokenIssuerService
                        .issueForUser(
                                tm,
                                app,
                                tenant,
                                consoleClient,
                                List.of(BuiltInRoles.TENANT_MANAGER))
                        .tokenValue();
        String appMgrToken = accessTokenIssuerService.issueForAppManager(appManager).tokenValue();

        // List and detail show mfaEnabled=true
        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}",
                                        app.getId(),
                                        tenant.getId(),
                                        regularUser.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tmToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaEnabled").value(true));

        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users",
                                        app.getId(),
                                        tenant.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tmToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].mfaEnabled").value(true));

        // Tenant Manager cannot reset another Tenant Manager's MFA -> 403
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/mfa/reset",
                                        app.getId(),
                                        tenant.getId(),
                                        tm.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tmToken))
                .andExpect(status().isForbidden());

        // Tenant Manager resets regularUser's MFA -> 204, audit event, email
        long outboxBefore = mailOutboxRepository.count();
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/mfa/reset",
                                        app.getId(),
                                        tenant.getId(),
                                        regularUser.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tmToken))
                .andExpect(status().isNoContent());

        assertThat(mailOutboxRepository.count()).isEqualTo(outboxBefore + 1);
        List<MailOutboxMessage> outbox = mailOutboxRepository.findAll();
        assertThat(outbox)
                .anySatisfy(
                        m -> {
                            assertThat(m.getRecipient()).isEqualTo(regularUser.getEmail());
                            assertThat(m.getTemplateName()).isEqualTo("app-mfa-disabled");
                        });

        List<AuditEvent> events = auditEventRepository.findAll();
        assertThat(events)
                .anySatisfy(
                        e -> {
                            assertThat(e.getEventType())
                                    .isEqualTo(AuditEventType.MFA_DISABLED.name());
                            assertThat(e.getTargetId()).isEqualTo(regularUser.getId());
                            assertThat(e.getDetails()).containsEntry("reason", "MANAGER_RESET");
                        });

        // Detail now reports mfaEnabled=false
        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}",
                                        app.getId(),
                                        tenant.getId(),
                                        regularUser.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tmToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaEnabled").value(false));

        // Second reset when user has no MFA -> 204 and no extra email
        long outboxAfterFirst = mailOutboxRepository.count();
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/mfa/reset",
                                        app.getId(),
                                        tenant.getId(),
                                        regularUser.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tmToken))
                .andExpect(status().isNoContent());
        assertThat(mailOutboxRepository.count()).isEqualTo(outboxAfterFirst);

        // App Manager CAN reset a Tenant Manager's MFA -> 204
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/mfa/reset",
                                        app.getId(),
                                        tenant.getId(),
                                        tm.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + appMgrToken))
                .andExpect(status().isNoContent());
    }

    private void enableMfa(UUID appId, UUID userId) {
        MfaOwner owner = new MfaOwner.UserOwner(appId, userId);
        MfaFactorService.MfaSetupResult setup =
                mfaFactorService.startSetup(owner, MfaPolicy.OPTIONAL);
        TotpParameters params = new TotpParameters("SHA1", 6, Duration.ofSeconds(30));
        long step = clock.instant().getEpochSecond() / 30L;
        mfaFactorService.confirm(
                owner, totpService.generate(params, Base32.decode(setup.secret()), step));
    }
}
