package com.company.uaa.service.token;

import java.time.Instant;

public record RotationResult(String rawRefreshToken, Instant expiresAt, SessionSubject subject) {
}
