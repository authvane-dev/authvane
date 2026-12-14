package dev.authvane.core.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppManagerStatus;
import dev.authvane.core.model.MfaPolicy;
import dev.authvane.core.model.Tenant;
import dev.authvane.core.model.User;
import dev.authvane.core.model.UserStatus;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.repository.UserRepository;
import dev.authvane.core.service.AppProvisioningService;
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
class AppMfaEnrollmentTest {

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
    @Autowired private AppRepository appRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordService passwordService;
    @Autowired private TotpService totpService;

    @BeforeEach
    void resetClock() {
        clock.setInstant(Instant.now().truncatedTo(ChronoUnit.SECONDS));
    }

    @Test
    void requiredPolicyForcesSetupAndOffStillChallengesActiveFactor() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppManager manager =
                appManagerRepository.saveAndFlush(
                        AppManager.builder()
                                .email("aenr-mgr-" + suffix + "@example.com")
                                .firstName("Owner")
                                .lastName("Enr")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        App app = appProvisioningService.createApp(manager.getId(), "Enr App", "aenr-" + suffix);
        app.setMfaPolicy(MfaPolicy.REQUIRED);
        appRepository.saveAndFlush(app);

        Tenant tenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "aenr-t-" + suffix, "Enr Tenant", false);
        String clientId = "console_" + app.getSlug();
        String email = "aenr-user-" + suffix + "@example.com";
        userRepository.saveAndFlush(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email(email)
                        .passwordHash(passwordService.hash("Password123!"))
                        .status(UserStatus.ACTIVE)
                        .build());

        String tokenEndpoint = "/v1/" + app.getSlug() + "/auth/token";
        String setupEndpoint = "/v1/" + app.getSlug() + "/auth/mfa/totp/setup";

        // Step 1: password grant -> 401 mfa_enrollment_required
        MvcResult enrollRes =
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
                        .andExpect(jsonPath("$.code").value("mfa_enrollment_required"))
                        .andExpect(jsonPath("$.methods[0]").value("totp"))
                        .andReturn();
        String mfaToken =
                objectMapper
                        .readTree(enrollRes.getResponse().getContentAsString())
                        .get("mfaToken")
                        .asText();

        // Recovery code cannot finish enrollment
        mockMvc.perform(
                        post(tokenEndpoint)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"grantType\":\"mfa_recovery_code\",\"clientId\":\""
                                                + clientId
                                                + "\",\"mfaToken\":\""
                                                + mfaToken
                                                + "\",\"recoveryCode\":\"AAAAA-BBBBB\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_mfa_code"));

        // Step 2: setup returns secret & otpauthUri
        MvcResult setupRes =
                mockMvc.perform(
                                post(setupEndpoint)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"clientId\":\""
                                                        + clientId
                                                        + "\",\"mfaToken\":\""
                                                        + mfaToken
                                                        + "\"}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.secret").isNotEmpty())
                        .andExpect(jsonPath("$.otpauthUri").isNotEmpty())
                        .andReturn();
        String secret =
                objectMapper
                        .readTree(setupRes.getResponse().getContentAsString())
                        .get("secret")
                        .asText();

        // Step 3: mfa_otp finishes enrollment and returns tokens + recovery codes
        mockMvc.perform(
                        post(tokenEndpoint)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"grantType\":\"mfa_otp\",\"clientId\":\""
                                                + clientId
                                                + "\",\"mfaToken\":\""
                                                + mfaToken
                                                + "\",\"code\":\""
                                                + totpCode(secret)
                                                + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.mfaRecoveryCodes.length()").value(10));

        // Even if app policy becomes OFF, the user with an active factor is still challenged
        app.setMfaPolicy(MfaPolicy.OFF);
        appRepository.saveAndFlush(app);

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
                .andExpect(jsonPath("$.code").value("mfa_required"));
    }

    private String totpCode(String base32Secret) {
        TotpParameters params = new TotpParameters("SHA1", 6, Duration.ofSeconds(30));
        long step = clock.instant().getEpochSecond() / 30L;
        return totpService.generate(params, Base32.decode(base32Secret), step);
    }
}
