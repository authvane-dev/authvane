package dev.authvane.core.service;

import java.time.Instant;

public record RotationResult(
        String rawRefreshToken,
        Instant expiresAt,
        SessionSubject subject,
        Instant sessionStartedAt,
        String scope) {}
