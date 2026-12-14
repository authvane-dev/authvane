package dev.authvane.core.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.dto.PasswordGrantRequest;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppManagerStatus;
import dev.authvane.core.model.AuditEventType;
import dev.authvane.core.model.Client;
import dev.authvane.core.model.ClientStatus;
import dev.authvane.core.model.ClientType;
import dev.authvane.core.model.Tenant;
import dev.authvane.core.model.User;
import dev.authvane.core.model.UserStatus;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.AuditEventRepository;
import dev.authvane.core.repository.ClientRepository;
import dev.authvane.core.repository.UserRepository;
import dev.authvane.core.service.AppProvisioningService;
import dev.authvane.core.service.PasswordService;
import dev.authvane.core.service.TenantProvisioningService;
import dev.authvane.core.support.IntegrationTest;
import dev.authvane.core.support.MutableClock;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
class AppLoginLockoutTest {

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
    @Autowired private ClientRepository clientRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AuditEventRepository auditEventRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private PasswordService passwordService;
    @Autowired private AuthvaneProperties authvaneProperties;
    @Autowired private MeterRegistry meterRegistry;
    @Autowired private MutableClock clock;

    private App app;
    private Tenant tenant;
    private Client client;
    private static final String PASSWORD = "UserPass123!";

    @BeforeEach
    void setUp() {
        clock.setInstant(Instant.parse("2026-12-10T10:00:00Z"));
        authvaneProperties.getSecurity().getLoginLockout().setEnabled(true);
        authvaneProperties.getSecurity().getLoginLockout().setMaxFailedAttempts(10);
        authvaneProperties.getSecurity().getLoginLockout().setFailureWindow(Duration.ofMinutes(15));
        authvaneProperties.getSecurity().getLoginLockout().setBaseDuration(Duration.ofMinutes(15));
        authvaneProperties.getSecurity().getLoginLockout().setMaxDuration(Duration.ofHours(24));

        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("App")
                                .lastName("Manager")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        String slug = "lock-app-" + UUID.randomUUID().toString().substring(0, 8);
        app = appProvisioningService.createApp(manager.getId(), "Lock App", slug);
        tenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "default", "Default Tenant", false);
        client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId(
                                        "pub-client-"
                                                + UUID.randomUUID().toString().substring(0, 8))
                                .name("Public Client")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .allowedOrigins(List.of("https://example.com"))
                                .build());
    }

    @AfterEach
    void tearDown() {
        authvaneProperties.getSecurity().getLoginLockout().setEnabled(true);
        authvaneProperties.getSecurity().getLoginLockout().setMaxFailedAttempts(10);
        authvaneProperties.getSecurity().getLoginLockout().setFailureWindow(Duration.ofMinutes(15));
        authvaneProperties.getSecurity().getLoginLockout().setBaseDuration(Duration.ofMinutes(15));
        authvaneProperties.getSecurity().getLoginLockout().setMaxDuration(Duration.ofHours(24));
    }

    private User createUser() {
        return userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email("user-" + UUID.randomUUID() + "@example.com")
                        .firstName("End")
                        .lastName("User")
                        .passwordHash(passwordService.hash(PASSWORD))
                        .status(UserStatus.ACTIVE)
                        .build());
    }

    private void attemptLogin(String email, String password, int expectedStatus) throws Exception {
        PasswordGrantRequest req = new PasswordGrantRequest(client.getClientId(), email, password);
        var res =
                mockMvc.perform(
                                post("/v1/{appSlug}/auth/token", app.getSlug())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(req)))
                        .andExpect(status().is(expectedStatus));
        if (expectedStatus == 401) {
            res.andExpect(jsonPath("$.code").value("invalid_credentials"));
        }
    }

    @Test
    @DisplayName(
            "App user locks after max failures, rejects correct password while locked, resets after expiry")
    void appUserLockoutLifecycle() throws Exception {
        User user = createUser();
        double beforeCounter =
                meterRegistry.counter("authvane.auth.lockouts", "scope", "app").count();

        for (int i = 0; i < 10; i++) {
            attemptLogin(user.getEmail(), "WrongPass" + i, 401);
        }

        User locked = userRepository.findById(user.getId()).orElseThrow();
        assertNotNull(locked.getLockedUntil());
        assertEquals(1, locked.getLockoutCount());
        assertEquals(
                beforeCounter + 1.0,
                meterRegistry.counter("authvane.auth.lockouts", "scope", "app").count());

        // Correct password rejected while locked
        attemptLogin(user.getEmail(), PASSWORD, 401);
        assertTrue(
                auditEventRepository.findAll().stream()
                        .anyMatch(
                                e ->
                                        AuditEventType.LOGIN_FAILED.name().equals(e.getEventType())
                                                && user.getId().equals(e.getTargetId())
                                                && "ACCOUNT_LOCKED"
                                                        .equals(e.getDetails().get("reason"))));

        // Advance past lock -> succeeds and resets
        clock.advance(Duration.ofMinutes(15).plusSeconds(1));
        attemptLogin(user.getEmail(), PASSWORD, 200);

        User unlocked = userRepository.findById(user.getId()).orElseThrow();
        assertNull(unlocked.getLockedUntil());
        assertEquals(0, unlocked.getLockoutCount());
        assertEquals(0, unlocked.getFailedLoginCount());
    }

    @Test
    @DisplayName("20 parallel wrong passwords on app user produce at most one ACCOUNT_LOCKED")
    void concurrentAppUserFailures() throws Exception {
        User user = createUser();
        int threads = 20;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(
                    executor.submit(
                            () -> {
                                ready.countDown();
                                start.await();
                                attemptLogin(user.getEmail(), "WrongPass!", 401);
                                return null;
                            }));
        }

        ready.await();
        start.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        executor.shutdown();

        User reloaded = userRepository.findById(user.getId()).orElseThrow();
        assertNotNull(reloaded.getLockedUntil());
        assertEquals(1, reloaded.getLockoutCount());

        long lockEvents =
                auditEventRepository.findAll().stream()
                        .filter(
                                e ->
                                        AuditEventType.ACCOUNT_LOCKED
                                                        .name()
                                                        .equals(e.getEventType())
                                                && user.getId().equals(e.getTargetId()))
                        .count();
        assertEquals(1L, lockEvents);
    }
}
