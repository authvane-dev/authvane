package com.company.uaa.service.ratelimit.impl;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.service.ratelimit.RateLimitPolicy;
import com.company.uaa.service.ratelimit.RateLimiterService;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.TimeMeter;
import java.time.Clock;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RateLimiterServiceImpl implements RateLimiterService {

    private final Clock clock;

    private static final long MAX_BUCKETS = 100_000L;

    // Cache holding buckets keyed by policy + key, expiring 1 hour after last access
    private final Cache<String, Bucket> buckets =
            Caffeine.newBuilder()
                    .maximumSize(MAX_BUCKETS)
                    .expireAfterAccess(1, TimeUnit.HOURS)
                    .build();

    /**
     * Checks if the rate limit has been exceeded and consumes 1 token. Throws ApiException with
     * RATE_LIMITED error code and Retry-After duration if exceeded.
     */
    public void checkAndConsume(RateLimitPolicy policy, String key) {
        Bucket bucket = resolveBucket(policy, key);
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);

        if (!probe.isConsumed()) {
            long retryAfterNanos = probe.getNanosToWaitForRefill();
            long retryAfterSeconds =
                    Math.max(1, (long) Math.ceil(retryAfterNanos / 1_000_000_000.0));
            throw new ApiException(
                    ErrorCode.RATE_LIMITED,
                    "Rate limit exceeded for "
                            + policy.name()
                            + ". Please retry in "
                            + retryAfterSeconds
                            + " seconds.",
                    retryAfterSeconds);
        }
    }

    /** Consumes 1 token from the bucket without throwing an exception if depleted. */
    public void consume(RateLimitPolicy policy, String key) {
        Bucket bucket = resolveBucket(policy, key);
        bucket.tryConsume(1);
    }

    /** Checks whether the bucket has 0 tokens available without consuming any tokens. */
    public boolean isBlocked(RateLimitPolicy policy, String key) {
        Bucket bucket = resolveBucket(policy, key);
        return bucket.getAvailableTokens() <= 0;
    }

    public void reset() {
        buckets.invalidateAll();
    }

    private Bucket resolveBucket(RateLimitPolicy policy, String key) {
        String cacheKey = policy.name() + ":" + key;
        return buckets.get(cacheKey, k -> createNewBucket(policy));
    }

    private Bucket createNewBucket(RateLimitPolicy policy) {
        TimeMeter timeMeter =
                new TimeMeter() {
                    @Override
                    public long currentTimeNanos() {
                        return clock.instant().toEpochMilli() * 1_000_000L;
                    }

                    @Override
                    public boolean isWallClockBased() {
                        return true;
                    }
                };

        Bandwidth limit =
                Bandwidth.builder()
                        .capacity(policy.getCapacity())
                        .refillIntervally(policy.getCapacity(), policy.getDuration())
                        .build();

        return Bucket.builder().withCustomTimePrecision(timeMeter).addLimit(limit).build();
    }
}
