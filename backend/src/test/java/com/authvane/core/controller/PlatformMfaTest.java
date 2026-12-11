package com.authvane.core.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.MailOutboxMessage;
import com.authvane.core.model.MfaPolicy;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.MailOutboxRepository;
import com.authvane.core.repository.RefreshTokenRepository;
import com.authvane.core.service.MfaFactorService;
import com.authvane.core.service.MfaOwner;
import com.authvane.core.service.PasswordService;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class PlatformMfaTest {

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
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private PasswordService passwordService;
    @Autowired private MfaFactorService mfaFactorService;
    @Autowired private TotpService totpService;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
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
    void activeFactorRequiresMfaAndAcceptsTotpAndRecoveryCode() throws Exception {
        String email = "plat-mfa-" + UUID.randomUUID() + "@example.com";
        AppManager manager = createManager(email);
        MfaOwner owner = new MfaOwner.AppManagerOwner(manager.getId());
        MfaFactorService.MfaSetupResult setup =
                mfaFactorService.startSetup(owner, MfaPolicy.OPTIONAL);
        List<String> recoveryCodes = mfaFactorService.confirm(owner, totpCode(setup.secret()));

        // Advance past confirmation step
        clock.advance(Duration.ofSeconds(30));

        long refreshCountBefore = refreshTokenRepository.count();
        MvcResult loginResult =
                mockMvc.perform(
                                post("/v1/platform/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(loginBody(email)))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.code").value("mfa_required"))
                        .andExpect(jsonPath("$.mfaToken").isNotEmpty())
                        .andExpect(jsonPath("$.mfaTokenExpiresIn").value(300))
                        .andExpect(jsonPath("$.methods[0]").value("totp"))
                        .andExpect(jsonPath("$.methods[1]").value("recovery_code"))
                        .andReturn();

        // No refresh token created on first factor alone
        assertThat(refreshTokenRepository.count()).isEqualTo(refreshCountBefore);

        String mfaToken =
                objectMapper
                        .readTree(loginResult.getResponse().getContentAsString())
                        .get("mfaToken")
                        .asText();

        // Verify with TOTP code
        String code = totpCode(setup.secret());
        mockMvc.perform(
                        post("/v1/platform/auth/mfa/verify")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"mfaToken\":\""
                                                + mfaToken
                                                + "\",\"code\":\""
                                                + code
                                                + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.mfaRecoveryCodes").doesNotExist());

        // Second login: same TOTP code cannot be reused
        MvcResult login2 =
                mockMvc.perform(
                                post("/v1/platform/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(loginBody(email)))
                        .andExpect(status().isUnauthorized())
                        .andReturn();
        String mfaToken2 =
                objectMapper
                        .readTree(login2.getResponse().getContentAsString())
                        .get("mfaToken")
                        .asText();

        mockMvc.perform(
                        post("/v1/platform/auth/mfa/verify")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"mfaToken\":\""
                                                + mfaToken2
                                                + "\",\"code\":\""
                                                + code
                                                + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_mfa_code"));

        // Verify with recovery code -> succeeds & sends email
        long outboxBefore = mailOutboxRepository.count();
        mockMvc.perform(
                        post("/v1/platform/auth/mfa/verify")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"mfaToken\":\""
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
                            assertThat(m.getTemplateName())
                                    .isEqualTo("platform-mfa-recovery-code-used");
                        });
    }

    @Test
    void requiredPolicyForcesSetupAndReturnsRecoveryCodesOnce() throws Exception {
        properties.getMfa().setPlatformPolicy("REQUIRED");
        String email = "plat-enroll-" + UUID.randomUUID() + "@example.com";
        createManager(email);

        MvcResult loginResult =
                mockMvc.perform(
                                post("/v1/platform/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(loginBody(email)))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.code").value("mfa_enrollment_required"))
                        .andExpect(jsonPath("$.mfaToken").isNotEmpty())
                        .andExpect(jsonPath("$.methods[0]").value("totp"))
                        .andReturn();
        String mfaToken =
                objectMapper
                        .readTree(loginResult.getResponse().getContentAsString())
                        .get("mfaToken")
                        .asText();

        // Recovery code cannot finish enrollment
        mockMvc.perform(
                        post("/v1/platform/auth/mfa/verify")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"mfaToken\":\""
                                                + mfaToken
                                                + "\",\"recoveryCode\":\"AAAAA-BBBBB\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_mfa_code"));

        // Setup returns secret & otpauthUri
        MvcResult setupResult =
                mockMvc.perform(
                                post("/v1/platform/auth/mfa/totp/setup")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"mfaToken\":\"" + mfaToken + "\"}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.secret").isNotEmpty())
                        .andExpect(jsonPath("$.otpauthUri").isNotEmpty())
                        .andReturn();
        JsonNode setupJson = objectMapper.readTree(setupResult.getResponse().getContentAsString());
        String secret = setupJson.get("secret").asText();

        // Verify finishes setup and returns tokens + recovery codes
        mockMvc.perform(
                        post("/v1/platform/auth/mfa/verify")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"mfaToken\":\""
                                                + mfaToken
                                                + "\",\"code\":\""
                                                + totpCode(secret)
                                                + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.mfaRecoveryCodes.length()").value(10));
    }

    @Test
    void wrongCodesAcrossChallengesLockAccountAndPasswordAloneDoesNotResetCounters()
            throws Exception {
        String email = "plat-lock-" + UUID.randomUUID() + "@example.com";
        AppManager manager = createManager(email);
        MfaOwner owner = new MfaOwner.AppManagerOwner(manager.getId());
        MfaFactorService.MfaSetupResult setup =
                mfaFactorService.startSetup(owner, MfaPolicy.OPTIONAL);
        mfaFactorService.confirm(owner, totpCode(setup.secret()));

        // Default maxFailedAttempts is 10, challengeMaxAttempts is 5 -> 2 challenges x 5 wrong
        // codes = 10 failures -> locked!
        for (int challengeIdx = 0; challengeIdx < 2; challengeIdx++) {
            MvcResult loginResult =
                    mockMvc.perform(
                                    post("/v1/platform/auth/login")
                                            .contentType(MediaType.APPLICATION_JSON)
                                            .content(loginBody(email)))
                            .andExpect(status().isUnauthorized())
                            .andExpect(jsonPath("$.code").value("mfa_required"))
                            .andReturn();
            String token =
                    objectMapper
                            .readTree(loginResult.getResponse().getContentAsString())
                            .get("mfaToken")
                            .asText();

            for (int attempt = 0; attempt < 5; attempt++) {
                mockMvc.perform(
                                post("/v1/platform/auth/mfa/verify")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"mfaToken\":\""
                                                        + token
                                                        + "\",\"code\":\"000000\"}"))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.code").value("invalid_mfa_code"));
            }
        }

        // Account is now locked -> next login returns invalid_credentials (not mfa_required)
        AppManager reloaded = appManagerRepository.findById(manager.getId()).orElseThrow();
        assertThat(reloaded.getLockedUntil()).isNotNull();

        mockMvc.perform(
                        post("/v1/platform/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(loginBody(email)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));
    }

    private AppManager createManager(String email) {
        return appManagerRepository.saveAndFlush(
                AppManager.builder()
                        .email(email)
                        .passwordHash(passwordService.hash("Password123!"))
                        .firstName("Platform")
                        .lastName("Manager")
                        .status(AppManagerStatus.ACTIVE)
                        .build());
    }

    private String loginBody(String email) {
        return "{\"email\":\"" + email + "\",\"password\":\"Password123!\"}";
    }

    private String totpCode(String base32Secret) {
        TotpParameters params = new TotpParameters("SHA1", 6, Duration.ofSeconds(30));
        long step = clock.instant().getEpochSecond() / 30L;
        return totpService.generate(params, Base32.decode(base32Secret), step);
    }
}
