package com.authvane.core.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.dto.AppForgotPasswordRequest;
import com.authvane.core.dto.AppRegisterRequest;
import com.authvane.core.dto.PasswordResetRequest;
import com.authvane.core.dto.PlatformSignupRequest;
import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.Client;
import com.authvane.core.model.ClientStatus;
import com.authvane.core.model.ClientType;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.MailOutboxRepository;
import com.authvane.core.repository.MailThrottleEventRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.repository.VerificationTokenRepository;
import com.authvane.core.support.IntegrationTest;
import com.authvane.core.support.MutableClock;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class MailThrottleTest {

    @TestConfiguration
    static class TestClockConfig {
        @Bean
        @Primary
        public MutableClock mutableClock() {
            return new MutableClock(Instant.parse("2026-12-10T10:00:00Z"));
        }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private MailOutboxRepository mailOutboxRepository;
    @Autowired private MailThrottleEventRepository mailThrottleEventRepository;
    @Autowired private VerificationTokenRepository verificationTokenRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private ExpiredTokenCleanupService expiredTokenCleanupService;
    @Autowired private PasswordService passwordService;
    @Autowired private AuthvaneProperties authvaneProperties;
    @Autowired private MeterRegistry meterRegistry;
    @Autowired private MutableClock clock;

    @BeforeEach
    void setUp() {
        clock.setInstant(Instant.parse("2026-12-10T10:00:00Z"));
        mailOutboxRepository.deleteAll();
        mailThrottleEventRepository.deleteAll();
        authvaneProperties.getSecurity().getMailThrottle().setEnabled(true);
        authvaneProperties.getSecurity().getMailThrottle().setMaxPerRecipient(3);
        authvaneProperties.getSecurity().getMailThrottle().setWindow(Duration.ofHours(1));
        authvaneProperties.getSecurity().getMailThrottle().setRetention(Duration.ofHours(24));
    }

    @AfterEach
    void tearDown() {
        authvaneProperties.getSecurity().getMailThrottle().setEnabled(true);
        authvaneProperties.getSecurity().getMailThrottle().setMaxPerRecipient(3);
        authvaneProperties.getSecurity().getMailThrottle().setWindow(Duration.ofHours(1));
        authvaneProperties.getSecurity().getMailThrottle().setRetention(Duration.ofHours(24));
    }

    @Test
    @DisplayName(
            "Platform forgot-password throttles after limit, resumes after window, and cleans up after retention")
    void platformForgotPasswordThrottlingAndCleanup() throws Exception {
        String email = "throttle-mgr-" + UUID.randomUUID() + "@example.com";
        appManagerRepository.save(
                AppManager.builder()
                        .email(email)
                        .firstName("Throttle")
                        .lastName("Mgr")
                        .passwordHash(passwordService.hash("ManagerPass123!"))
                        .status(AppManagerStatus.ACTIVE)
                        .build());

        double beforeCounter =
                meterRegistry
                        .counter(
                                "authvane.mail.throttled",
                                "scope",
                                "platform",
                                "category",
                                "PASSWORD_RESET")
                        .count();

        PasswordResetRequest req = PasswordResetRequest.builder().email(email).build();
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(
                            post("/v1/platform/auth/password/forgot")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isAccepted());
        }

        long outboxAfter3 = mailOutboxRepository.count();
        long tokensAfter3 = verificationTokenRepository.count();
        assertEquals(3L, outboxAfter3);

        // 4th request returns 204, adds no outbox row, issues no token, increments counter
        mockMvc.perform(
                        post("/v1/platform/auth/password/forgot")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isAccepted());

        assertEquals(outboxAfter3, mailOutboxRepository.count());
        assertEquals(tokensAfter3, verificationTokenRepository.count());
        assertEquals(
                beforeCounter + 1.0,
                meterRegistry
                        .counter(
                                "authvane.mail.throttled",
                                "scope",
                                "platform",
                                "category",
                                "PASSWORD_RESET")
                        .count());

        // Advance past 1h window -> next request sends email again
        clock.advance(Duration.ofHours(1).plusSeconds(1));
        mockMvc.perform(
                        post("/v1/platform/auth/password/forgot")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isAccepted());
        assertEquals(outboxAfter3 + 1, mailOutboxRepository.count());

        // Advance 23h30m: original 3 rows are >24h old, 4th row is <24h old
        clock.advance(Duration.ofHours(23).plusMinutes(30));
        expiredTokenCleanupService.cleanupExpiredTokens();
        assertEquals(1L, mailThrottleEventRepository.count());
    }

    @Test
    @DisplayName(
            "App forgot-password has separate limit per app and platform, and ACCOUNT_EXISTS is throttled")
    void appForgotPasswordAndAccountExistsThrottling() throws Exception {
        String sharedEmail = "shared-" + UUID.randomUUID() + "@example.com";
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email(sharedEmail)
                                .firstName("Shared")
                                .lastName("Owner")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        App app =
                appProvisioningService.createApp(
                        manager.getId(),
                        "Throttle App",
                        "th-app-" + UUID.randomUUID().toString().substring(0, 8));
        Tenant tenant =
                tenantProvisioningService.createTenant(app.getId(), "default", "Default", true);
        Client client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("pub-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Public")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .allowedOrigins(List.of("https://example.com"))
                                .build());

        userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email(sharedEmail)
                        .firstName("End")
                        .lastName("User")
                        .passwordHash(passwordService.hash("UserPass123!"))
                        .status(UserStatus.ACTIVE)
                        .build());

        // Exhaust platform PASSWORD_RESET limit
        PasswordResetRequest platformForgot =
                PasswordResetRequest.builder().email(sharedEmail).build();
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(
                            post("/v1/platform/auth/password/forgot")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(objectMapper.writeValueAsString(platformForgot)))
                    .andExpect(status().isAccepted());
        }
        assertEquals(3L, mailOutboxRepository.count());

        // App PASSWORD_RESET for the same email has its own independent limit of 3
        AppForgotPasswordRequest appForgot =
                AppForgotPasswordRequest.builder()
                        .clientId(client.getClientId())
                        .email(sharedEmail)
                        .build();
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(
                            post("/v1/{appSlug}/auth/password/forgot", app.getSlug())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(objectMapper.writeValueAsString(appForgot)))
                    .andExpect(status().isAccepted());
        }
        assertEquals(6L, mailOutboxRepository.count());

        // Platform ACCOUNT_EXISTS throttling on existing email
        for (int i = 0; i < 4; i++) {
            PlatformSignupRequest signupReq =
                    PlatformSignupRequest.builder()
                            .email(sharedEmail)
                            .password("ManagerPass123!")
                            .firstName("Shared")
                            .lastName("Owner")
                            .appName("Another App " + i)
                            .appSlug("another-" + UUID.randomUUID().toString().substring(0, 8))
                            .build();
            mockMvc.perform(
                            post("/v1/platform/auth/signup")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(objectMapper.writeValueAsString(signupReq)))
                    .andExpect(status().isAccepted());
        }
        assertEquals(9L, mailOutboxRepository.count());

        // App ACCOUNT_EXISTS throttling on existing email
        for (int i = 0; i < 4; i++) {
            AppRegisterRequest regReq =
                    AppRegisterRequest.builder()
                            .clientId(client.getClientId())
                            .tenantSlug(tenant.getSlug())
                            .email(sharedEmail)
                            .password("UserPass123!")
                            .firstName("End")
                            .lastName("User")
                            .build();
            mockMvc.perform(
                            post("/v1/{appSlug}/auth/register", app.getSlug())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(objectMapper.writeValueAsString(regReq)))
                    .andExpect(status().isAccepted());
        }
        assertEquals(12L, mailOutboxRepository.count());
    }

    @Test
    @DisplayName("Disabled throttling writes no throttle rows and never blocks")
    void disabledThrottlingWritesNothing() throws Exception {
        authvaneProperties.getSecurity().getMailThrottle().setEnabled(false);
        String email = "disabled-throttle-" + UUID.randomUUID() + "@example.com";
        appManagerRepository.save(
                AppManager.builder()
                        .email(email)
                        .firstName("No")
                        .lastName("Throttle")
                        .passwordHash(passwordService.hash("ManagerPass123!"))
                        .status(AppManagerStatus.ACTIVE)
                        .build());

        PasswordResetRequest req = PasswordResetRequest.builder().email(email).build();
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(
                            post("/v1/platform/auth/password/forgot")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isAccepted());
        }
        assertEquals(5L, mailOutboxRepository.count());
        assertEquals(0L, mailThrottleEventRepository.count());
    }
}
