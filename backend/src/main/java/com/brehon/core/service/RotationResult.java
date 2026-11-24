package com.brehon.core.service;

import java.time.Instant;

public record RotationResult(String rawRefreshToken, Instant expiresAt, SessionSubject subject) {}
