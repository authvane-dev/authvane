package com.company.brehon.service;

import java.util.UUID;

public sealed interface SessionSubject
        permits SessionSubject.UserSession, SessionSubject.AppManagerSession {

    record UserSession(UUID userId, UUID appId, UUID tenantId, UUID clientId)
            implements SessionSubject {}

    record AppManagerSession(UUID appManagerId) implements SessionSubject {}
}
