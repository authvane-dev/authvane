package com.company.uaa.service.ratelimit;

import lombok.Getter;

import java.time.Duration;

@Getter
public enum RateLimitPolicy {
    LOGIN_PER_IP(10, Duration.ofMinutes(1)),
    FAILED_LOGIN_PER_ACCOUNT(5, Duration.ofMinutes(15)),
    PASSWORD_RESET_PER_EMAIL(3, Duration.ofHours(1)),
    REGISTER_PER_IP(5, Duration.ofHours(1));

    private final long capacity;
    private final Duration duration;

    RateLimitPolicy(long capacity, Duration duration) {
        this.capacity = capacity;
        this.duration = duration;
    }
}
