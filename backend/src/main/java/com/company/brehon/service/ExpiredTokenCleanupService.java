package com.company.brehon.service;

import java.time.Instant;

public interface ExpiredTokenCleanupService {
    public void cleanupExpiredTokens();

    public int cleanupExpiredRefreshTokens(Instant threshold);

    public int cleanupExpiredVerificationTokens(Instant threshold);
}
