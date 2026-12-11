package com.authvane.core.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.BuiltInRoles;
import com.authvane.core.model.Client;
import com.authvane.core.model.MailOutboxMessage;
import com.authvane.core.model.Role;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.User;
import com.authvane.core.model.UserRole;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.MailOutboxRepository;
import com.authvane.core.repository.RoleRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.repository.UserRoleRepository;
import com.authvane.core.service.AccessTokenIssuerService;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.TenantProvisioningService;
import com.authvane.core.service.TotpParameters;
import com.authvane.core.service.TotpService;
import com.authvane.core.service.support.Base32;
import com.authvane.core.support.IntegrationTest;
import com.authvane.core.support.MutableClock;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class MeMfaControllerTest {

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        public MutableClock mutableClock() {
            return new MutableClock(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private MutableClock clock;
    @Autowired private AuthvaneProperties properties;
    @Autowired private TotpService totpService;
    @Autowired private AccessTokenIssuerService accessTokenIssuerService;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private ClientRepository clientRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private MailOutboxRepository mailOutboxRepository;

    private String originalPlatformPolicy;

    @BeforeEach
    void setUp() {
        originalPlatformPolicy = properties.getMfa().getPlatformPolicy();
        properties.getMfa().setPlatformPolicy("OPTIONAL");
        clock.setInstant(Instant.now().truncatedTo(ChronoUnit.SECONDS));
    }

    @AfterEach
    void tearDown() {
        properties.getMfa().setPlatformPolicy(originalPlatformPolicy);
    }

    @Test
    void appManagerSelfServiceFlowAndDisableEmail() throws Exception {
        AppManager manager =
                appManagerRepository.saveAndFlush(
                        AppManager.builder()
                                .email("me-mfa-" + UUID.randomUUID() + "@example.com")
                                .firstName("Ada")
                                .lastName("Lovelace")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        String token = accessTokenIssuerService.issueForAppManager(manager).tokenValue();

        // Initial status: disabled
        mockMvc.perform(get("/api/v1/me/mfa").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.method").doesNotExist())
                .andExpect(jsonPath("$.recoveryCodesRemaining").value(0))
                .andExpect(jsonPath("$.policy").value("OPTIONAL"));

        // /api/v1/me reports mfaEnabled=false
        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaEnabled").value(false));

        // Start setup
        MvcResult setupResult =
                mockMvc.perform(
                                post("/api/v1/me/mfa/totp/setup")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.secret").isNotEmpty())
                        .andExpect(jsonPath("$.otpauthUri").isNotEmpty())
                        .andExpect(jsonPath("$.algorithm").value("SHA1"))
                        .andExpect(jsonPath("$.digits").value(6))
                        .andExpect(jsonPath("$.period").value(30))
                        .andReturn();
        JsonNode setupJson = objectMapper.readTree(setupResult.getResponse().getContentAsString());
        String secret = setupJson.get("secret").asText();

        // Confirm with valid TOTP code
        String code1 = totpCode(secret);
        mockMvc.perform(
                        post("/api/v1/me/mfa/totp/confirm")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"code\":\"" + code1 + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recoveryCodes.length()").value(10));

        // /api/v1/me now reports mfaEnabled=true
        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaEnabled").value(true));

        // Regenerate recovery codes on next step
        clock.advance(Duration.ofSeconds(30));
        String code2 = totpCode(secret);
        MvcResult regenResult =
                mockMvc.perform(
                                post("/api/v1/me/mfa/recovery-codes")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"code\":\"" + code2 + "\"}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.recoveryCodes.length()").value(10))
                        .andReturn();
        String recoveryCode =
                objectMapper
                        .readTree(regenResult.getResponse().getContentAsString())
                        .get("recoveryCodes")
                        .get(0)
                        .asText();

        // Policy REQUIRED refuses turning off
        properties.getMfa().setPlatformPolicy("REQUIRED");
        mockMvc.perform(
                        delete("/api/v1/me/mfa")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"recoveryCode\":\"" + recoveryCode + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("mfa_required_by_policy"));

        // Policy OPTIONAL allows turning off with recovery code and sends email
        properties.getMfa().setPlatformPolicy("OPTIONAL");
        long outboxBefore = mailOutboxRepository.count();
        mockMvc.perform(
                        delete("/api/v1/me/mfa")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"recoveryCode\":\"" + recoveryCode + "\"}"))
                .andExpect(status().isNoContent());

        assertThat(mailOutboxRepository.count()).isEqualTo(outboxBefore + 1);
        List<MailOutboxMessage> outboxEntries = mailOutboxRepository.findAll();
        assertThat(outboxEntries)
                .anySatisfy(
                        entry -> {
                            assertThat(entry.getRecipient()).isEqualTo(manager.getEmail());
                            assertThat(entry.getTemplateName()).isEqualTo("platform-mfa-disabled");
                        });
    }

    @Test
    void policyOffRefusesSetupAndTenantManagerGetsForbidden() throws Exception {
        AppManager manager =
                appManagerRepository.saveAndFlush(
                        AppManager.builder()
                                .email("me-mfa-off-" + UUID.randomUUID() + "@example.com")
                                .firstName("Grace")
                                .lastName("Hopper")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        String managerToken = accessTokenIssuerService.issueForAppManager(manager).tokenValue();

        properties.getMfa().setPlatformPolicy("OFF");
        mockMvc.perform(
                        post("/api/v1/me/mfa/totp/setup")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("mfa_disabled"));

        // Unauthenticated gets 401
        mockMvc.perform(get("/api/v1/me/mfa")).andExpect(status().isUnauthorized());

        // Tenant Manager token gets 403
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        App app =
                appProvisioningService.createApp(manager.getId(), "MFA TM App", "mfa-tm-" + suffix);
        Tenant tenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "tm-t-" + suffix, "TM Tenant", false);
        User tm =
                userRepository.saveAndFlush(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("tm-" + suffix + "@example.com")
                                .status(UserStatus.ACTIVE)
                                .build());
        Role tmRole =
                roleRepository
                        .findByTenantIdAndName(tenant.getId(), BuiltInRoles.TENANT_MANAGER)
                        .orElseThrow();
        userRoleRepository.saveAndFlush(new UserRole(tm, tmRole, tenant));
        Client consoleClient =
                clientRepository
                        .findByAppIdAndClientId(app.getId(), "console_" + app.getSlug())
                        .orElseThrow();
        String tmToken =
                accessTokenIssuerService
                        .issueForUser(
                                tm,
                                app,
                                tenant,
                                consoleClient,
                                List.of(BuiltInRoles.TENANT_MANAGER))
                        .tokenValue();

        mockMvc.perform(
                        get("/api/v1/me/mfa")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tmToken))
                .andExpect(status().isForbidden());
    }

    private String totpCode(String base32Secret) {
        TotpParameters params = new TotpParameters("SHA1", 6, Duration.ofSeconds(30));
        long step = clock.instant().getEpochSecond() / 30L;
        return totpService.generate(params, Base32.decode(base32Secret), step);
    }
}
