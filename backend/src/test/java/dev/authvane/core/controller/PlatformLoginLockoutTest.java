package dev.authvane.core.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.dto.PlatformLoginRequest;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AppManagerStatus;
import dev.authvane.core.model.AuditEvent;
import dev.authvane.core.model.AuditEventType;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.AuditEventRepository;
import dev.authvane.core.service.PasswordService;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class PlatformLoginLockoutTest {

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
    @Autowired private AuditEventRepository auditEventRepository;
    @Autowired private AuthvaneProperties authvaneProperties;
    @Autowired private MeterRegistry meterRegistry;
    @Autowired private MutableClock clock;
    @MockitoSpyBean private PasswordService passwordService;

    private static final String PASSWORD = "SecurePassword123!";

    @BeforeEach
    void setUp() {
        clock.setInstant(Instant.parse("2026-12-10T10:00:00Z"));
        authvaneProperties.getSecurity().getLoginLockout().setEnabled(true);
        authvaneProperties.getSecurity().getLoginLockout().setMaxFailedAttempts(10);
        authvaneProperties.getSecurity().getLoginLockout().setFailureWindow(Duration.ofMinutes(15));
        authvaneProperties.getSecurity().getLoginLockout().setBaseDuration(Duration.ofMinutes(15));
        authvaneProperties.getSecurity().getLoginLockout().setMaxDuration(Duration.ofHours(24));
    }

    @AfterEach
    void tearDown() {
        authvaneProperties.getSecurity().getLoginLockout().setEnabled(true);
        authvaneProperties.getSecurity().getLoginLockout().setMaxFailedAttempts(10);
        authvaneProperties.getSecurity().getLoginLockout().setFailureWindow(Duration.ofMinutes(15));
        authvaneProperties.getSecurity().getLoginLockout().setBaseDuration(Duration.ofMinutes(15));
        authvaneProperties.getSecurity().getLoginLockout().setMaxDuration(Duration.ofHours(24));
    }

    private AppManager createManager() {
        return appManagerRepository.save(
                AppManager.builder()
                        .email("lockout-" + UUID.randomUUID() + "@example.com")
                        .firstName("Lock")
                        .lastName("Out")
                        .passwordHash(passwordService.hash(PASSWORD))
                        .status(AppManagerStatus.ACTIVE)
                        .build());
    }

    private void attemptLogin(String email, String password, int expectedStatus) throws Exception {
        PlatformLoginRequest req =
                PlatformLoginRequest.builder().email(email).password(password).build();
        var result =
                mockMvc.perform(
                                post("/v1/platform/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(req)))
                        .andExpect(status().is(expectedStatus));
        if (expectedStatus == 401) {
            result.andExpect(jsonPath("$.code").value("invalid_credentials"));
        }
    }

    @Test
    @DisplayName(
            "Tenth wrong password locks account, dummy check runs while locked, expiry restores login and resets counters")
    void lockLifecycleAndDummyCheck() throws Exception {
        AppManager manager = createManager();
        double beforeCounter =
                meterRegistry.counter("authvane.auth.lockouts", "scope", "platform").count();

        for (int i = 0; i < 9; i++) {
            attemptLogin(manager.getEmail(), "WrongPass" + i, 401);
        }
        AppManager afterNine = appManagerRepository.findById(manager.getId()).orElseThrow();
        assertEquals(9, afterNine.getFailedLoginCount());
        assertNull(afterNine.getLockedUntil());

        // 10th wrong password locks the account
        attemptLogin(manager.getEmail(), "WrongPass9", 401);
        AppManager locked = appManagerRepository.findById(manager.getId()).orElseThrow();
        assertEquals(0, locked.getFailedLoginCount());
        assertNull(locked.getFailedLoginWindowStartedAt());
        assertEquals(1, locked.getLockoutCount());
        assertEquals(clock.instant().plus(Duration.ofMinutes(15)), locked.getLockedUntil());
        assertEquals(
                beforeCounter + 1.0,
                meterRegistry.counter("authvane.auth.lockouts", "scope", "platform").count());

        assertTrue(
                auditEventRepository.findAll().stream()
                        .anyMatch(
                                e ->
                                        AuditEventType.ACCOUNT_LOCKED
                                                        .name()
                                                        .equals(e.getEventType())
                                                && manager.getId().equals(e.getTargetId())));

        // Correct password while locked fails with 401 invalid_credentials and calls dummy check
        clearInvocations(passwordService);
        attemptLogin(manager.getEmail(), PASSWORD, 401);
        verify(passwordService).matchesOrDummy(PASSWORD, null);

        List<AuditEvent> lockedFailures =
                auditEventRepository.findAll().stream()
                        .filter(
                                e ->
                                        AuditEventType.LOGIN_FAILED.name().equals(e.getEventType())
                                                && manager.getId().equals(e.getTargetId())
                                                && "ACCOUNT_LOCKED"
                                                        .equals(e.getDetails().get("reason")))
                        .toList();
        assertEquals(1, lockedFailures.size());

        // Advance past lock duration -> correct password succeeds and resets all four columns
        clock.advance(Duration.ofMinutes(15).plusSeconds(1));
        attemptLogin(manager.getEmail(), PASSWORD, 200);

        AppManager unlocked = appManagerRepository.findById(manager.getId()).orElseThrow();
        assertEquals(0, unlocked.getFailedLoginCount());
        assertNull(unlocked.getFailedLoginWindowStartedAt());
        assertNull(unlocked.getLockedUntil());
        assertEquals(0, unlocked.getLockoutCount());
    }

    @Test
    @DisplayName("Consecutive lockouts double duration and cap at maxDuration")
    void exponentialBackoffAndCap() throws Exception {
        authvaneProperties.getSecurity().getLoginLockout().setMaxFailedAttempts(3);
        authvaneProperties.getSecurity().getLoginLockout().setBaseDuration(Duration.ofMinutes(15));
        authvaneProperties.getSecurity().getLoginLockout().setMaxDuration(Duration.ofMinutes(45));

        AppManager manager = createManager();

        // 1st lockout: 15m
        for (int i = 0; i < 3; i++) {
            attemptLogin(manager.getEmail(), "Wrong!", 401);
        }
        AppManager after1 = appManagerRepository.findById(manager.getId()).orElseThrow();
        assertEquals(clock.instant().plus(Duration.ofMinutes(15)), after1.getLockedUntil());
        assertEquals(1, after1.getLockoutCount());

        // Expire 1st lock, trigger 2nd lockout: 30m
        clock.advance(Duration.ofMinutes(16));
        for (int i = 0; i < 3; i++) {
            attemptLogin(manager.getEmail(), "Wrong!", 401);
        }
        AppManager after2 = appManagerRepository.findById(manager.getId()).orElseThrow();
        assertEquals(clock.instant().plus(Duration.ofMinutes(30)), after2.getLockedUntil());
        assertEquals(2, after2.getLockoutCount());

        // Expire 2nd lock, trigger 3rd lockout: capped at 45m (not 60m)
        clock.advance(Duration.ofMinutes(31));
        for (int i = 0; i < 3; i++) {
            attemptLogin(manager.getEmail(), "Wrong!", 401);
        }
        AppManager after3 = appManagerRepository.findById(manager.getId()).orElseThrow();
        assertEquals(clock.instant().plus(Duration.ofMinutes(45)), after3.getLockedUntil());
        assertEquals(3, after3.getLockoutCount());
    }

    @Test
    @DisplayName("Failures older than failureWindow restart the window")
    void expiredWindowRestartsCount() throws Exception {
        authvaneProperties.getSecurity().getLoginLockout().setMaxFailedAttempts(4);
        AppManager manager = createManager();

        for (int i = 0; i < 3; i++) {
            attemptLogin(manager.getEmail(), "Wrong!", 401);
        }
        clock.advance(Duration.ofMinutes(15).plusSeconds(1));

        attemptLogin(manager.getEmail(), "Wrong!", 401);
        AppManager reloaded = appManagerRepository.findById(manager.getId()).orElseThrow();
        assertEquals(1, reloaded.getFailedLoginCount());
        assertNull(reloaded.getLockedUntil());
    }

    @Test
    @DisplayName("Disabled lockout writes nothing and never locks")
    void disabledLockoutDoesNothing() throws Exception {
        authvaneProperties.getSecurity().getLoginLockout().setEnabled(false);
        authvaneProperties.getSecurity().getLoginLockout().setMaxFailedAttempts(3);
        AppManager manager = createManager();

        for (int i = 0; i < 5; i++) {
            attemptLogin(manager.getEmail(), "Wrong!", 401);
        }
        AppManager reloaded = appManagerRepository.findById(manager.getId()).orElseThrow();
        assertEquals(0, reloaded.getFailedLoginCount());
        assertNull(reloaded.getLockedUntil());

        attemptLogin(manager.getEmail(), PASSWORD, 200);
    }

    @Test
    @DisplayName("Unknown email writes nothing")
    void unknownEmailWritesNothing() throws Exception {
        long countBefore = appManagerRepository.count();
        attemptLogin("nobody-" + UUID.randomUUID() + "@example.com", "Wrong!", 401);
        assertEquals(countBefore, appManagerRepository.count());
    }

    @Test
    @DisplayName("20 parallel wrong passwords produce expected lock and at most one ACCOUNT_LOCKED")
    void concurrentFailuresProduceAtMostOneLockEvent() throws Exception {
        authvaneProperties.getSecurity().getLoginLockout().setMaxFailedAttempts(10);
        AppManager manager = createManager();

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
                                attemptLogin(manager.getEmail(), "WrongPass!", 401);
                                return null;
                            }));
        }

        ready.await();
        start.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        executor.shutdown();

        AppManager reloaded = appManagerRepository.findById(manager.getId()).orElseThrow();
        assertNotNull(reloaded.getLockedUntil());
        assertEquals(1, reloaded.getLockoutCount());
        assertEquals(0, reloaded.getFailedLoginCount());

        long lockEvents =
                auditEventRepository.findAll().stream()
                        .filter(
                                e ->
                                        AuditEventType.ACCOUNT_LOCKED
                                                        .name()
                                                        .equals(e.getEventType())
                                                && manager.getId().equals(e.getTargetId()))
                        .count();
        assertEquals(1L, lockEvents);
    }
}
