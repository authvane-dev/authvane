package com.company.brehon.service;

import lombok.Getter;

@Getter
public enum ScheduledJob {
    EXPIRED_TOKEN_CLEANUP(7_281_001L),
    SIGNING_KEY_RETIREMENT(7_281_002L),
    UNVERIFIED_SIGNUP_CLEANUP(7_281_003L),
    AUDIT_EVENT_RETENTION(7_281_004L);

    private final long lockKey;

    ScheduledJob(long lockKey) {
        this.lockKey = lockKey;
    }
}
