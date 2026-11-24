package com.authvane.core.model;

public enum RevocationReason {
    LOGOUT,
    REUSE_DETECTED,
    PASSWORD_CHANGED,
    ACCOUNT_DISABLED,
    TENANT_DISABLED,
    APP_DISABLED,
    CLIENT_DISABLED,
    SESSION_EXPIRED
}
