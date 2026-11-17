package com.company.uaa.service.ratelimit;

import static org.junit.jupiter.api.Assertions.*;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.service.ratelimit.impl.RateLimiterServiceImpl;
import com.company.uaa.support.MutableClock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    private MutableClock clock;
    private RateLimiterService rateLimiter;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.now());
        rateLimiter = new RateLimiterServiceImpl(clock);
    }

    @Test
    @DisplayName("Should allow requests up to capacity and block excess requests")
    void testRateLimiterCapacityAndBlock() {
        String testIp = "192.168.1.50";
        RateLimitPolicy policy = RateLimitPolicy.LOGIN_PER_IP; // Capacity 10 per minute

        // Consume 10 times successfully
        for (int i = 0; i < 10; i++) {
            assertDoesNotThrow(() -> rateLimiter.checkAndConsume(policy, testIp));
        }

        // 11th request must fail with RATE_LIMITED
        ApiException ex =
                assertThrows(ApiException.class, () -> rateLimiter.checkAndConsume(policy, testIp));
        assertEquals(ErrorCode.RATE_LIMITED, ex.getErrorCode());
        assertNotNull(ex.getRetryAfterSeconds());
        assertTrue(ex.getRetryAfterSeconds() > 0);

        // isBlocked should return true
        assertTrue(rateLimiter.isBlocked(policy, testIp));

        // Advance clock by 1 minute
        clock.advance(Duration.ofMinutes(1));

        // After refill, request should succeed
        assertDoesNotThrow(() -> rateLimiter.checkAndConsume(policy, testIp));
    }
}
