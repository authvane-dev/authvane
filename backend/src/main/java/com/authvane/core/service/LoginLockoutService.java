package com.authvane.core.service;

import com.authvane.core.model.AppManager;
import com.authvane.core.model.User;
import java.time.Instant;
import java.util.UUID;

public interface LoginLockoutService {

    boolean isLocked(Instant lockedUntil);

    Instant activeLockedUntil(Instant lockedUntil);

    void recordAppManagerFailure(UUID appManagerId, String normalizedEmail, String clientIp);

    void recordUserFailure(UUID appId, UUID userId, String normalizedEmail, String clientIp);

    void recordAppManagerSuccess(AppManager manager);

    void recordUserSuccess(User user);

    void clearAppManager(AppManager manager, String reason);

    void clearUser(User user, UUID appId, UUID tenantId, String reason);
}
