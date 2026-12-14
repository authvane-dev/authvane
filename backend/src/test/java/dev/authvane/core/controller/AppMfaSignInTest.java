package dev.authvane.core.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppManagerStatus;
import dev.authvane.core.model.Client;
import dev.authvane.core.model.ClientStatus;
import dev.authvane.core.model.ClientType;
import dev.authvane.core.model.MailOutboxMessage;
import dev.authvane.core.model.MfaPolicy;
import dev.authvane.core.model.Tenant;
import dev.authvane.core.model.User;
import dev.authvane.core.model.UserStatus;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.ClientRepository;
import dev.authvane.core.repository.MailOutboxRepository;
import dev.authvane.core.repository.RefreshTokenRepository;
import dev.authvane.core.repository.UserRepository;
import dev.authvane.core.service.AppProvisioningService;
import dev.authvane.core.service.MfaFactorService;
import dev.authvane.core.service.MfaOwner;
import dev.authvane.core.service.PasswordService;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class AppMfaSignInTest {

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
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private ClientRepository clientRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordService passwordService;
    @Autowired private MfaFactorService mfaFactorService;
    @Autowired private TotpService totpService;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private MailOutboxRepository mailOutboxRepository;

    @BeforeEach
    void resetClock() {
        clock.setInstant(Instant.now().truncatedTo(ChronoUnit.SECONDS));
    }

    @Test
    void passwordGrantWithMfaRequiresSecondFactorAndRefreshNeverAsksForCode() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppManager manager =
                appManagerRepository.saveAndFlush(
                        AppManager.builder()
                                .email("amfa-mgr-" + suffix + "@example.com")
                                .firstName("Owner")
                                .lastName("Mfa")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        App app = appProvisioningService.createApp(manager.getId(), "MFA App", "amfa-" + suffix);
        Tenant tenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "amfa-t-" + suffix, "MFA Tenant", false);
        String clientId = "console_" + app.getSlug();
        Client otherClient =
                clientRepository.saveAndFlush(
                        Client.builder()
                                .app(app)
                                .clientId("other_" + suffix)
                                .name("Other Client")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .build());

        String email = "amfa-user-" + suffix + "@example.com";
        User user =
                userRepository.saveAndFlush(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email(email)
                                .passwordHash(passwordService.hash("Password123!"))
                                .firstName("App")
                                .lastName("User")
                                .status(UserStatus.ACTIVE)
                                .build());

        MfaOwner owner = new MfaOwner.UserOwner(app.getId(), user.getId());
        MfaFactorService.MfaSetupResult setup =
                mfaFactorService.startSetup(owner, MfaPolicy.OPTIONAL);
        List<String> recoveryCodes = mfaFactorService.confirm(owner, totpCode(setup.secret()));
        clock.advance(Duration.ofSeconds(30));

        String tokenEndpoint = "/v1/" + app.getSlug() + "/auth/token";

        // Step 1: password grant -> 401 mfa_required, no refresh token created
        long refreshBefore = refreshTokenRepository.count();
        MvcResult step1 =
                mockMvc.perform(
                                post(tokenEndpoint)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"grantType\":\"password\",\"clientId\":\""
                                                        + clientId
                                                        + "\",\"email\":\""
                                                        + email
                                                        + "\",\"password\":\"Password123!\"}"))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.code").value("mfa_required"))
                        .andExpect(jsonPath("$.mfaToken").isNotEmpty())
                        .andExpect(jsonPath("$.mfaTokenExpiresIn").value(300))
                        .andExpect(jsonPath("$.methods[0]").value("totp"))
                        .andExpect(jsonPath("$.methods[1]").value("recovery_code"))
                        .andReturn();
        assertThat(refreshTokenRepository.count()).isEqualTo(refreshBefore);

        String mfaToken =
                objectMapper
                        .readTree(step1.getResponse().getContentAsString())
                        .get("mfaToken")
                        .asText();

        // Different clientId is rejected with invalid_grant
        mockMvc.perform(
                        post(tokenEndpoint)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"grantType\":\"mfa_otp\",\"clientId\":\""
                                                + otherClient.getClientId()
                                                + "\",\"mfaToken\":\""
                                                + mfaToken
                                                + "\",\"code\":\""
                                                + totpCode(setup.secret())
                                                + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));

        // Valid mfa_otp issues tokens
        MvcResult otpRes =
                mockMvc.perform(
                                post(tokenEndpoint)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"grantType\":\"mfa_otp\",\"clientId\":\""
                                                        + clientId
                                                        + "\",\"mfaToken\":\""
                                                        + mfaToken
                                                        + "\",\"code\":\""
                                                        + totpCode(setup.secret())
                                                        + "\"}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accessToken").isNotEmpty())
                        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                        .andReturn();
        String refreshToken =
                objectMapper
                        .readTree(otpRes.getResponse().getContentAsString())
                        .get("refreshToken")
                        .asText();

        // Refresh grant never asks for MFA
        mockMvc.perform(
                        post(tokenEndpoint)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"grantType\":\"refresh_token\",\"clientId\":\""
                                                + clientId
                                                + "\",\"refreshToken\":\""
                                                + refreshToken
                                                + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        // Recovery code grant succeeds and sends email
        MvcResult step2 =
                mockMvc.perform(
                                post(tokenEndpoint)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"grantType\":\"password\",\"clientId\":\""
                                                        + clientId
                                                        + "\",\"email\":\""
                                                        + email
                                                        + "\",\"password\":\"Password123!\"}"))
                        .andExpect(status().isUnauthorized())
                        .andReturn();
        String mfaToken2 =
                objectMapper
                        .readTree(step2.getResponse().getContentAsString())
                        .get("mfaToken")
                        .asText();

        long outboxBefore = mailOutboxRepository.count();
        mockMvc.perform(
                        post(tokenEndpoint)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"grantType\":\"mfa_recovery_code\",\"clientId\":\""
                                                + clientId
                                                + "\",\"mfaToken\":\""
                                                + mfaToken2
                                                + "\",\"recoveryCode\":\""
                                                + recoveryCodes.get(0)
                                                + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        assertThat(mailOutboxRepository.count()).isEqualTo(outboxBefore + 1);
        List<MailOutboxMessage> outbox = mailOutboxRepository.findAll();
        assertThat(outbox)
                .anySatisfy(
                        m -> {
                            assertThat(m.getRecipient()).isEqualTo(email);
                            assertThat(m.getTemplateName()).isEqualTo("app-mfa-recovery-code-used");
                        });
    }

    @Test
    void wrongCodesAcrossChallengesLockUserAccount() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppManager manager =
                appManagerRepository.saveAndFlush(
                        AppManager.builder()
                                .email("amfa-lk-" + suffix + "@example.com")
                                .firstName("Owner")
                                .lastName("Lock")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        App app = appProvisioningService.createApp(manager.getId(), "Lock App", "amfalk-" + suffix);
        Tenant tenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "amfalk-t-" + suffix, "Lock Tenant", false);
        String clientId = "console_" + app.getSlug();
        String email = "amfalk-user-" + suffix + "@example.com";
        User user =
                userRepository.saveAndFlush(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email(email)
                                .passwordHash(passwordService.hash("Password123!"))
                                .status(UserStatus.ACTIVE)
                                .build());

        MfaOwner owner = new MfaOwner.UserOwner(app.getId(), user.getId());
        MfaFactorService.MfaSetupResult setup =
                mfaFactorService.startSetup(owner, MfaPolicy.OPTIONAL);
        mfaFactorService.confirm(owner, totpCode(setup.secret()));

        String tokenEndpoint = "/v1/" + app.getSlug() + "/auth/token";
        for (int c = 0; c < 2; c++) {
            MvcResult res =
                    mockMvc.perform(
                                    post(tokenEndpoint)
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content(
                                                    "{\"grantType\":\"password\",\"clientId\":\""
                                                            + clientId
                                                            + "\",\"email\":\""
                                                            + email
                                                            + "\",\"password\":\"Password123!\"}"))
                            .andExpect(status().isUnauthorized())
                            .andExpect(jsonPath("$.code").value("mfa_required"))
                            .andReturn();
            String tok =
                    objectMapper
                            .readTree(res.getResponse().getContentAsString())
                            .get("mfaToken")
                            .asText();
            for (int a = 0; a < 5; a++) {
                mockMvc.perform(
                                post(tokenEndpoint)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"grantType\":\"mfa_otp\",\"clientId\":\""
                                                        + clientId
                                                        + "\",\"mfaToken\":\""
                                                        + tok
                                                        + "\",\"code\":\"000000\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.code").value("invalid_mfa_code"));
            }
        }

        assertThat(userRepository.findById(user.getId()).orElseThrow().getLockedUntil())
                .isNotNull();
    }

    private String totpCode(String base32Secret) {
        TotpParameters params = new TotpParameters("SHA1", 6, Duration.ofSeconds(30));
        long step = clock.instant().getEpochSecond() / 30L;
        return totpService.generate(params, Base32.decode(base32Secret), step);
    }
}
