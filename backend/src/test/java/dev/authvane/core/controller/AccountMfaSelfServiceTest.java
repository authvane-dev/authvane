package dev.authvane.core.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppManagerStatus;
import dev.authvane.core.model.Client;
import dev.authvane.core.model.MailOutboxMessage;
import dev.authvane.core.model.MfaPolicy;
import dev.authvane.core.model.Tenant;
import dev.authvane.core.model.User;
import dev.authvane.core.model.UserStatus;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.repository.ClientRepository;
import dev.authvane.core.repository.MailOutboxRepository;
import dev.authvane.core.repository.UserRepository;
import dev.authvane.core.service.AccessTokenIssuerService;
import dev.authvane.core.service.AppProvisioningService;
import dev.authvane.core.service.TenantProvisioningService;
import dev.authvane.core.service.TotpParameters;
import dev.authvane.core.service.TotpService;
import dev.authvane.core.service.support.Base32;
import dev.authvane.core.support.IntegrationTest;
import dev.authvane.core.support.MutableClock;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class AccountMfaSelfServiceTest {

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
    @Autowired private TotpService totpService;
    @Autowired private AccessTokenIssuerService accessTokenIssuerService;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppRepository appRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private ClientRepository clientRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private MailOutboxRepository mailOutboxRepository;

    @BeforeEach
    void resetClock() {
        clock.setInstant(Instant.now().truncatedTo(ChronoUnit.SECONDS));
    }

    @Test
    void fullAppUserSelfServiceFlowAndPolicyRefusals() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppManager manager =
                appManagerRepository.saveAndFlush(
                        AppManager.builder()
                                .email("ss-mgr-" + suffix + "@example.com")
                                .firstName("Owner")
                                .lastName("User")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        App app = appProvisioningService.createApp(manager.getId(), "Self App", "ss-app-" + suffix);
        Tenant tenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "ss-t-" + suffix, "Self Tenant", false);
        User user =
                userRepository.saveAndFlush(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("ss-user-" + suffix + "@example.com")
                                .firstName("Self")
                                .lastName("User")
                                .status(UserStatus.ACTIVE)
                                .build());
        Client consoleClient =
                clientRepository
                        .findByAppIdAndClientId(app.getId(), "console_" + app.getSlug())
                        .orElseThrow();
        String token =
                accessTokenIssuerService
                        .issueForUser(user, app, tenant, consoleClient, List.of())
                        .tokenValue();
        String base = "/v1/" + app.getSlug() + "/account/mfa";

        // Policy OFF refuses setup
        app.setMfaPolicy(MfaPolicy.OFF);
        appRepository.saveAndFlush(app);
        mockMvc.perform(
                        post(base + "/totp/setup")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("mfa_disabled"));

        // Policy OPTIONAL allows setup & confirm
        app.setMfaPolicy(MfaPolicy.OPTIONAL);
        appRepository.saveAndFlush(app);

        MvcResult setupRes =
                mockMvc.perform(
                                post(base + "/totp/setup")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.secret").isNotEmpty())
                        .andReturn();
        String secret =
                objectMapper
                        .readTree(setupRes.getResponse().getContentAsString())
                        .get("secret")
                        .asText();

        mockMvc.perform(
                        post(base + "/totp/confirm")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"code\":\"" + totpCode(secret) + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recoveryCodes.length()").value(10));

        // Status shows enabled
        mockMvc.perform(get(base).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.method").value("TOTP"))
                .andExpect(jsonPath("$.recoveryCodesRemaining").value(10));

        // Regenerate recovery codes
        clock.advance(Duration.ofSeconds(30));
        MvcResult regenRes =
                mockMvc.perform(
                                post(base + "/recovery-codes")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"code\":\"" + totpCode(secret) + "\"}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.recoveryCodes.length()").value(10))
                        .andReturn();
        String recoveryCode =
                objectMapper
                        .readTree(regenRes.getResponse().getContentAsString())
                        .get("recoveryCodes")
                        .get(0)
                        .asText();

        // Policy REQUIRED refuses turning off
        app.setMfaPolicy(MfaPolicy.REQUIRED);
        appRepository.saveAndFlush(app);
        mockMvc.perform(
                        delete(base)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"recoveryCode\":\"" + recoveryCode + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("mfa_required_by_policy"));

        // Policy OPTIONAL allows turning off and sends app-mfa-disabled email
        app.setMfaPolicy(MfaPolicy.OPTIONAL);
        appRepository.saveAndFlush(app);
        long outboxBefore = mailOutboxRepository.count();
        mockMvc.perform(
                        delete(base)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"recoveryCode\":\"" + recoveryCode + "\"}"))
                .andExpect(status().isNoContent());

        assertThat(mailOutboxRepository.count()).isEqualTo(outboxBefore + 1);
        List<MailOutboxMessage> outbox = mailOutboxRepository.findAll();
        assertThat(outbox)
                .anySatisfy(
                        m -> {
                            assertThat(m.getRecipient()).isEqualTo(user.getEmail());
                            assertThat(m.getTemplateName()).isEqualTo("app-mfa-disabled");
                        });
    }

    private String totpCode(String base32Secret) {
        TotpParameters params = new TotpParameters("SHA1", 6, Duration.ofSeconds(30));
        long step = clock.instant().getEpochSecond() / 30L;
        return totpService.generate(params, Base32.decode(base32Secret), step);
    }
}
