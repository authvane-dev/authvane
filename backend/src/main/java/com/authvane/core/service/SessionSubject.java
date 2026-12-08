package com.authvane.core.service;

import java.util.UUID;

public sealed interface SessionSubject
        permits SessionSubject.UserSession, SessionSubject.AppManagerSession {

    record UserSession(
            UUID userId, UUID appId, UUID tenantId, UUID clientId, UUID identityProviderId)
            implements SessionSubject {
        public UserSession(UUID userId, UUID appId, UUID tenantId, UUID clientId) {
            this(userId, appId, tenantId, clientId, null);
        }
    }

    record AppManagerSession(UUID appManagerId) implements SessionSubject {}
}
