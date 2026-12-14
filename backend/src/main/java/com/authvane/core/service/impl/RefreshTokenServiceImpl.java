package com.authvane.core.service.impl;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.model.*;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.AuditTargetType;
import com.authvane.core.model.RevocationReason;
import com.authvane.core.repository.*;
import com.authvane.core.service.AuditEventService;
import com.authvane.core.service.RefreshTokenService;
import com.authvane.core.service.RotationResult;
import com.authvane.core.service.SecureTokenService;
import com.authvane.core.service.SessionStateCheckerService;
import com.authvane.core.service.SessionSubject;
import com.authvane.core.service.UuidV7;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenServiceImpl implements RefreshTokenService {

    private static final String INVALID_GRANT_DETAIL = "The refresh token is invalid or expired";

    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;
    private final AppRepository appRepository;
    private final TenantRepository tenantRepository;
    private final ClientRepository clientRepository;
    private final IdentityProviderRepository identityProviderRepository;
    private final AppManagerRepository appManagerRepository;
    private final SecureTokenService secureTokenGenerator;
    private final SessionStateCheckerService sessionStateChecker;
    private final AuditEventService auditEventService;
    private final AuthvaneProperties authvaneProperties;
    private final Clock clock;

    /** Starts a new session with a unique family_id and returns the first raw refresh token. */
    @Transactional
    public String startSession(SessionSubject subject) {
        UUID familyId = UuidV7.next(clock);
        Instant now = clock.instant();
        Duration ttl = authvaneProperties.getTokens().getRefreshTokenTtl();
        Instant expiresAt = now.plus(ttl);

        String rawToken = secureTokenGenerator.generate256BitToken();
        String tokenHash = secureTokenGenerator.sha256Hex(rawToken);

        RefreshToken entity = buildTokenEntity(subject, familyId, tokenHash, now, expiresAt);
        refreshTokenRepository.saveAndFlush(entity);

        return rawToken;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = ApiException.class)
    public RotationResult rotate(String rawToken, String expectedClientId, UUID expectedAppId) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new ApiException(ErrorCode.INVALID_GRANT, INVALID_GRANT_DETAIL);
        }

        Instant now = clock.instant();
        String tokenHash = secureTokenGenerator.sha256Hex(rawToken.trim());

        RefreshToken currentToken =
                refreshTokenRepository
                        .findByTokenHashForUpdate(tokenHash)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_GRANT, INVALID_GRANT_DETAIL));

        // 1. Scope check: platform tokens only on platform endpoints, app tokens only on their app
        if (!isInExpectedScope(currentToken, expectedAppId)) {
            throw new ApiException(ErrorCode.INVALID_GRANT, INVALID_GRANT_DETAIL);
        }

        // 2. Client check for user sessions
        if (currentToken.getUser() != null) {
            if (expectedClientId == null
                    || !currentToken.getClient().getClientId().equals(expectedClientId)) {
                throw new ApiException(ErrorCode.INVALID_GRANT, INVALID_GRANT_DETAIL);
            }
        }

        // 3. Revoked or expired tokens are rejected without side effects
        if (currentToken.getRevokedAt() != null || !now.isBefore(currentToken.getExpiresAt())) {
            throw new ApiException(ErrorCode.INVALID_GRANT, INVALID_GRANT_DETAIL);
        }

        UUID familyId = currentToken.getFamilyId();
        UUID appId = currentToken.getApp() != null ? currentToken.getApp().getId() : null;
        UUID tenantId = currentToken.getTenant() != null ? currentToken.getTenant().getId() : null;

        // 4. Reuse detection
        if (currentToken.getUsedAt() != null) {
            log.warn("Refresh token reuse detected for familyId={}. Revoking session.", familyId);
            revokeFamily(familyId, RevocationReason.REUSE_DETECTED, appId, tenantId, now);
            throw new ApiException(ErrorCode.INVALID_GRANT, INVALID_GRANT_DETAIL);
        }

        SessionSubject subject = extractSubject(currentToken);

        // 5. Owner and scope state
        Optional<RevocationReason> disabledReason = sessionStateChecker.check(subject);
        if (disabledReason.isPresent()) {
            revokeFamily(familyId, disabledReason.get(), appId, tenantId, now);
            throw new ApiException(ErrorCode.INVALID_GRANT, INVALID_GRANT_DETAIL);
        }

        // 6. Absolute session lifetime
        Instant maxLifetimeCutoff =
                currentToken
                        .getSessionStartedAt()
                        .plus(authvaneProperties.getTokens().getSessionMaxLifetime());
        if (!now.isBefore(maxLifetimeCutoff)) {
            revokeFamily(familyId, RevocationReason.SESSION_EXPIRED, appId, tenantId, now);
            throw new ApiException(ErrorCode.INVALID_GRANT, INVALID_GRANT_DETAIL);
        }

        // 7. Rotate
        currentToken.setUsedAt(now);
        refreshTokenRepository.saveAndFlush(currentToken);

        Instant standardExpiry = now.plus(authvaneProperties.getTokens().getRefreshTokenTtl());
        Instant newExpiresAt =
                standardExpiry.isBefore(maxLifetimeCutoff) ? standardExpiry : maxLifetimeCutoff;

        String newRawToken = secureTokenGenerator.generate256BitToken();
        String newTokenHash = secureTokenGenerator.sha256Hex(newRawToken);
        RefreshToken nextToken =
                buildTokenEntity(
                        subject,
                        familyId,
                        newTokenHash,
                        currentToken.getSessionStartedAt(),
                        newExpiresAt);
        refreshTokenRepository.saveAndFlush(nextToken);

        return new RotationResult(
                newRawToken,
                newExpiresAt,
                subject,
                currentToken.getSessionStartedAt(),
                currentToken.getScope());
    }

    private boolean isInExpectedScope(RefreshToken token, UUID expectedAppId) {
        if (expectedAppId == null) {
            return token.getAppManager() != null;
        }
        return token.getUser() != null
                && token.getApp() != null
                && token.getApp().getId().equals(expectedAppId);
    }

    private void revokeFamily(
            UUID familyId, RevocationReason reason, UUID appId, UUID tenantId, Instant now) {
        refreshTokenRepository.revokeByFamilyId(familyId, reason, now);
        AuditEventType eventType =
                reason == RevocationReason.REUSE_DETECTED
                        ? AuditEventType.REFRESH_TOKEN_REUSE_DETECTED
                        : AuditEventType.SESSION_REVOKED;
        auditEventService.record(
                appId,
                tenantId,
                eventType,
                AuditTargetType.SESSION,
                familyId,
                Map.of("reason", reason.name()));
    }

    @Override
    @Transactional
    public void revokeSession(String rawToken, RevocationReason reason, UUID expectedAppId) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        String tokenHash = secureTokenGenerator.sha256Hex(rawToken.trim());
        refreshTokenRepository
                .findByTokenHash(tokenHash)
                .filter(token -> isInExpectedScope(token, expectedAppId))
                .ifPresent(
                        token ->
                                refreshTokenRepository.revokeByFamilyId(
                                        token.getFamilyId(), reason, clock.instant()));
    }

    private RefreshToken buildTokenEntity(
            SessionSubject subject,
            UUID familyId,
            String tokenHash,
            Instant sessionStartedAt,
            Instant expiresAt) {
        if (subject instanceof SessionSubject.UserSession userSession) {
            IdentityProvider providerRef =
                    userSession.identityProviderId() != null
                            ? identityProviderRepository.getReferenceById(
                                    userSession.identityProviderId())
                            : null;
            return RefreshToken.builder()
                    .familyId(familyId)
                    .sessionStartedAt(sessionStartedAt)
                    .tokenHash(tokenHash)
                    .user(userRepository.getReferenceById(userSession.userId()))
                    .app(appRepository.getReferenceById(userSession.appId()))
                    .tenant(tenantRepository.getReferenceById(userSession.tenantId()))
                    .client(clientRepository.getReferenceById(userSession.clientId()))
                    .identityProvider(providerRef)
                    .expiresAt(expiresAt)
                    .scope(userSession.scope())
                    .build();
        } else if (subject instanceof SessionSubject.AppManagerSession managerSession) {
            return RefreshToken.builder()
                    .familyId(familyId)
                    .sessionStartedAt(sessionStartedAt)
                    .tokenHash(tokenHash)
                    .appManager(
                            appManagerRepository.getReferenceById(managerSession.appManagerId()))
                    .expiresAt(expiresAt)
                    .build();
        }
        throw new IllegalArgumentException("Unknown session subject: " + subject);
    }

    private SessionSubject extractSubject(RefreshToken token) {
        if (token.getUser() != null) {
            UUID providerId =
                    token.getIdentityProvider() != null
                            ? token.getIdentityProvider().getId()
                            : null;
            return new SessionSubject.UserSession(
                    token.getUser().getId(),
                    token.getApp().getId(),
                    token.getTenant().getId(),
                    token.getClient().getId(),
                    providerId,
                    token.getScope());
        } else if (token.getAppManager() != null) {
            return new SessionSubject.AppManagerSession(token.getAppManager().getId());
        }
        throw new IllegalStateException(
                "RefreshToken has neither user nor appManager: " + token.getId());
    }
}
