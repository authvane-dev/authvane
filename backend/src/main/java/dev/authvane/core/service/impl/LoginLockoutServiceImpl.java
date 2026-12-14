package dev.authvane.core.service.impl;

import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.model.AppManager;
import dev.authvane.core.model.AuditEventType;
import dev.authvane.core.model.AuditTargetType;
import dev.authvane.core.model.User;
import dev.authvane.core.repository.AppManagerRepository;
import dev.authvane.core.repository.UserRepository;
import dev.authvane.core.service.AuditEventService;
import dev.authvane.core.service.LoginLockoutService;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class LoginLockoutServiceImpl implements LoginLockoutService {

    private final AppManagerRepository appManagerRepository;
    private final UserRepository userRepository;
    private final AuditEventService auditEventService;
    private final AuthvaneProperties authvaneProperties;
    private final MeterRegistry meterRegistry;
    private final Clock clock;

    @Override
    public boolean isLocked(Instant lockedUntil) {
        if (!authvaneProperties.getSecurity().getLoginLockout().isEnabled()) {
            return false;
        }
        return lockedUntil != null && lockedUntil.isAfter(clock.instant());
    }

    @Override
    public Instant activeLockedUntil(Instant lockedUntil) {
        if (lockedUntil != null && lockedUntil.isAfter(clock.instant())) {
            return lockedUntil;
        }
        return null;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAppManagerFailure(
            UUID appManagerId, String normalizedEmail, String clientIp) {
        AuthvaneProperties.LoginLockout settings =
                authvaneProperties.getSecurity().getLoginLockout();
        if (!settings.isEnabled()) {
            return;
        }

        AppManager manager = appManagerRepository.findByIdForUpdate(appManagerId).orElse(null);
        if (manager == null) {
            return;
        }

        Instant now = clock.instant();
        if (manager.getLockedUntil() != null && manager.getLockedUntil().isAfter(now)) {
            return;
        }

        boolean locked =
                applyFailure(
                        now,
                        settings,
                        manager.getFailedLoginCount(),
                        manager.getFailedLoginWindowStartedAt(),
                        manager.getLockoutCount(),
                        (count, windowStart, lockedUntil, lockoutCount) -> {
                            manager.setFailedLoginCount(count);
                            manager.setFailedLoginWindowStartedAt(windowStart);
                            manager.setLockedUntil(lockedUntil);
                            manager.setLockoutCount(lockoutCount);
                        });
        appManagerRepository.save(manager);

        if (locked) {
            auditEventService.record(
                    null,
                    null,
                    AuditEventType.ACCOUNT_LOCKED,
                    AuditTargetType.APP_MANAGER,
                    manager.getId(),
                    Map.of(
                            "email",
                            normalizedEmail,
                            "ip",
                            clientIp,
                            "lockedUntil",
                            manager.getLockedUntil().toString(),
                            "lockoutCount",
                            manager.getLockoutCount()));
            meterRegistry.counter("authvane.auth.lockouts", "scope", "platform").increment();
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordUserFailure(
            UUID appId, UUID userId, String normalizedEmail, String clientIp) {
        AuthvaneProperties.LoginLockout settings =
                authvaneProperties.getSecurity().getLoginLockout();
        if (!settings.isEnabled()) {
            return;
        }

        User user = userRepository.findByIdForUpdate(userId).orElse(null);
        if (user == null) {
            return;
        }

        Instant now = clock.instant();
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            return;
        }

        boolean locked =
                applyFailure(
                        now,
                        settings,
                        user.getFailedLoginCount(),
                        user.getFailedLoginWindowStartedAt(),
                        user.getLockoutCount(),
                        (count, windowStart, lockedUntil, lockoutCount) -> {
                            user.setFailedLoginCount(count);
                            user.setFailedLoginWindowStartedAt(windowStart);
                            user.setLockedUntil(lockedUntil);
                            user.setLockoutCount(lockoutCount);
                        });
        userRepository.save(user);

        if (locked) {
            UUID tenantId = user.getTenant() != null ? user.getTenant().getId() : null;
            auditEventService.record(
                    appId,
                    tenantId,
                    AuditEventType.ACCOUNT_LOCKED,
                    AuditTargetType.USER,
                    user.getId(),
                    Map.of(
                            "email",
                            normalizedEmail,
                            "ip",
                            clientIp,
                            "lockedUntil",
                            user.getLockedUntil().toString(),
                            "lockoutCount",
                            user.getLockoutCount()));
            meterRegistry.counter("authvane.auth.lockouts", "scope", "app").increment();
        }
    }

    @Override
    public void recordAppManagerSuccess(AppManager manager) {
        if (!authvaneProperties.getSecurity().getLoginLockout().isEnabled()) {
            return;
        }
        if (hasAnyLockoutState(
                manager.getFailedLoginCount(),
                manager.getFailedLoginWindowStartedAt(),
                manager.getLockedUntil(),
                manager.getLockoutCount())) {
            manager.setFailedLoginCount(0);
            manager.setFailedLoginWindowStartedAt(null);
            manager.setLockedUntil(null);
            manager.setLockoutCount(0);
        }
    }

    @Override
    public void recordUserSuccess(User user) {
        if (!authvaneProperties.getSecurity().getLoginLockout().isEnabled()) {
            return;
        }
        if (hasAnyLockoutState(
                user.getFailedLoginCount(),
                user.getFailedLoginWindowStartedAt(),
                user.getLockedUntil(),
                user.getLockoutCount())) {
            user.setFailedLoginCount(0);
            user.setFailedLoginWindowStartedAt(null);
            user.setLockedUntil(null);
            user.setLockoutCount(0);
        }
    }

    @Override
    public void clearAppManager(AppManager manager, String reason) {
        boolean wasLocked =
                manager.getLockedUntil() != null
                        && manager.getLockedUntil().isAfter(clock.instant());
        if (hasAnyLockoutState(
                manager.getFailedLoginCount(),
                manager.getFailedLoginWindowStartedAt(),
                manager.getLockedUntil(),
                manager.getLockoutCount())) {
            manager.setFailedLoginCount(0);
            manager.setFailedLoginWindowStartedAt(null);
            manager.setLockedUntil(null);
            manager.setLockoutCount(0);
        }
        if (wasLocked) {
            auditEventService.record(
                    null,
                    null,
                    AuditEventType.ACCOUNT_UNLOCKED,
                    AuditTargetType.APP_MANAGER,
                    manager.getId(),
                    Map.of("reason", reason));
        }
    }

    @Override
    public void clearUser(User user, UUID appId, UUID tenantId, String reason) {
        boolean wasLocked =
                user.getLockedUntil() != null && user.getLockedUntil().isAfter(clock.instant());
        if (hasAnyLockoutState(
                user.getFailedLoginCount(),
                user.getFailedLoginWindowStartedAt(),
                user.getLockedUntil(),
                user.getLockoutCount())) {
            user.setFailedLoginCount(0);
            user.setFailedLoginWindowStartedAt(null);
            user.setLockedUntil(null);
            user.setLockoutCount(0);
        }
        if (wasLocked) {
            auditEventService.record(
                    appId,
                    tenantId,
                    AuditEventType.ACCOUNT_UNLOCKED,
                    AuditTargetType.USER,
                    user.getId(),
                    Map.of("reason", reason));
        }
    }

    @FunctionalInterface
    private interface LockoutStateWriter {
        void write(
                int failedLoginCount,
                Instant failedLoginWindowStartedAt,
                Instant lockedUntil,
                int lockoutCount);
    }

    private static boolean applyFailure(
            Instant now,
            AuthvaneProperties.LoginLockout settings,
            int currentCount,
            Instant currentWindowStart,
            int currentLockoutCount,
            LockoutStateWriter writer) {
        int nextCount;
        Instant nextWindowStart;
        if (currentWindowStart == null
                || !currentWindowStart.plus(settings.getFailureWindow()).isAfter(now)) {
            nextCount = 1;
            nextWindowStart = now;
        } else {
            nextCount = currentCount + 1;
            nextWindowStart = currentWindowStart;
        }

        if (nextCount >= settings.getMaxFailedAttempts()) {
            Duration lockDuration =
                    computeLockDuration(
                            settings.getBaseDuration(),
                            settings.getMaxDuration(),
                            currentLockoutCount);
            writer.write(0, null, now.plus(lockDuration), currentLockoutCount + 1);
            return true;
        }

        writer.write(nextCount, nextWindowStart, null, currentLockoutCount);
        return false;
    }

    private static Duration computeLockDuration(
            Duration baseDuration, Duration maxDuration, int lockoutCount) {
        Duration duration = baseDuration;
        for (int i = 0; i < lockoutCount; i++) {
            if (duration.compareTo(maxDuration) >= 0) {
                return maxDuration;
            }
            duration = duration.multipliedBy(2);
        }
        return duration.compareTo(maxDuration) > 0 ? maxDuration : duration;
    }

    private static boolean hasAnyLockoutState(
            int failedLoginCount,
            Instant failedLoginWindowStartedAt,
            Instant lockedUntil,
            int lockoutCount) {
        return failedLoginCount != 0
                || failedLoginWindowStartedAt != null
                || lockedUntil != null
                || lockoutCount != 0;
    }
}
