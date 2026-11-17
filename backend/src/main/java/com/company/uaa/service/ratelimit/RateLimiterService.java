package com.company.uaa.service.ratelimit;

public interface RateLimiterService {
    public void checkAndConsume(RateLimitPolicy policy, String key);

    public void consume(RateLimitPolicy policy, String key);

    public boolean isBlocked(RateLimitPolicy policy, String key);

    public void reset();
}
