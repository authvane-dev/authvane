package com.company.uaa.service.token.impl;

import com.company.uaa.config.UaaProperties;
import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.AuditEventType;
import com.company.uaa.model.enums.RevocationReason;
import com.company.uaa.repository.*;
import com.company.uaa.service.AuditEventService;
import com.company.uaa.service.SecureTokenService;
import com.company.uaa.service.token.RefreshTokenService;
import com.company.uaa.service.token.RotationResult;
import com.company.uaa.service.token.SessionStateCheckerService;
import com.company.uaa.service.token.SessionSubject;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenServiceImpl implements RefreshTokenService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;
    private final AppRepository appRepository;
    private final TenantRepository tenantRepository;
    private final ClientRepository clientRepository;
    private final AppManagerRepository appManagerRepository;
    private final SecureTokenService secureTokenGenerator;
    private final SessionStateCheckerService sessionStateChecker;
    private final AuditEventService auditEventService;
    private final UaaProperties uaaProperties;
    private final Clock clock;

    /** Starts a new session with a unique family_id and returns the first raw refresh token. */
    @Transactional
    public String startSession(SessionSubject subject) {
        UUID familyId = UUID.randomUUID();
        Instant now = clock.instant();
        Duration ttl = uaaProperties.getTokens().getRefreshTokenTtl();
        Instant expiresAt = now.plus(ttl);

        String rawToken = secureTokenGenerator.generate256BitToken();
        String tokenHash = secureTokenGenerator.sha256Hex(rawToken);

        RefreshToken entity = buildTokenEntity(subject, familyId, tokenHash, expiresAt);
        refreshTokenRepository.saveAndFlush(entity);

        return rawToken;
    }

    /**
     * Rotates a single-use refresh token. Enforces reuse detection, client matching, active entity
     * state, and 90-day max session lifetime.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public RotationResult rotate(String rawToken, String expectedClientId) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new ApiException(ErrorCode.INVALID_GRANT, "Refresh token cannot be blank");
        }

        Instant now = clock.instant();
        String tokenHash = secureTokenGenerator.sha256Hex(rawToken.trim());

        RefreshToken currentToken =
                refreshTokenRepository
                        .findByTokenHashForUpdate(tokenHash)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.INVALID_GRANT, "Invalid refresh token"));

        UUID familyId = currentToken.getFamilyId();
        UUID appId = currentToken.getApp() != null ? currentToken.getApp().getId() : null;
        UUID tenantId = currentToken.getTenant() != null ? currentToken.getTenant().getId() : null;

        // Check if already revoked or expired
        if (currentToken.getRevokedAt() != null || now.isAfter(currentToken.getExpiresAt())) {
            throw new ApiException(ErrorCode.INVALID_GRANT, "Refresh token is expired or revoked");
        }

        // Check client mismatch
        if (currentToken.getClient() != null && expectedClientId != null) {
            if (!currentToken.getClient().getClientId().equals(expectedClientId)) {
                throw new ApiException(
                        ErrorCode.INVALID_GRANT, "Client mismatch on refresh token rotation");
            }
        }

        // Check single-use reuse detection
        if (currentToken.getUsedAt() != null) {
            log.warn(
                    "Refresh token reuse detected for familyId={}. Revoking entire token family!",
                    familyId);
            refreshTokenRepository.revokeByFamilyId(familyId, RevocationReason.REUSE_DETECTED, now);

            auditEventService.record(
                    appId,
                    tenantId,
                    AuditEventType.LOGIN_FAILED,
                    "REFRESH_TOKEN",
                    currentToken.getId(),
                    Map.of("reason", "REUSE_DETECTED", "familyId", familyId.toString()));

            throw new ApiException(
                    ErrorCode.INVALID_GRANT,
                    "Refresh token reuse detected. Session has been revoked.");
        }

        SessionSubject subject = extractSubject(currentToken);

        // Check entity states (active user, tenant, app, client, manager)
        Optional<RevocationReason> disabledReason = sessionStateChecker.check(subject);
        if (disabledReason.isPresent()) {
            RevocationReason reason = disabledReason.get();
            log.warn("Session revoked during rotation due to {}: familyId={}", reason, familyId);
            refreshTokenRepository.revokeByFamilyId(familyId, reason, now);
            throw new ApiException(
                    ErrorCode.INVALID_GRANT, "Account or related entity is disabled: " + reason);
        }

        // Mark current token as used
        currentToken.setUsedAt(now);
        refreshTokenRepository.saveAndFlush(currentToken);

        // Enforce max session lifetime
        Instant sessionStartTime =
                refreshTokenRepository
                        .findSessionStartTime(familyId)
                        .orElse(currentToken.getCreatedAt());
        Instant maxLifetimeCutoff =
                sessionStartTime.plus(uaaProperties.getTokens().getSessionMaxLifetime());

        if (now.isAfter(maxLifetimeCutoff)) {
            log.warn("Session max lifetime exceeded for familyId={}", familyId);
            refreshTokenRepository.revokeByFamilyId(familyId, RevocationReason.LOGOUT, now);
            throw new ApiException(ErrorCode.INVALID_GRANT, "Maximum session lifetime exceeded");
        }

        Instant standardExpiry = now.plus(uaaProperties.getTokens().getRefreshTokenTtl());
        Instant newExpiresAt =
                standardExpiry.isBefore(maxLifetimeCutoff) ? standardExpiry : maxLifetimeCutoff;

        // Generate and persist new token
        String newRawToken = secureTokenGenerator.generate256BitToken();
        String newTokenHash = secureTokenGenerator.sha256Hex(newRawToken);

        RefreshToken nextToken = buildTokenEntity(subject, familyId, newTokenHash, newExpiresAt);
        refreshTokenRepository.saveAndFlush(nextToken);

        return new RotationResult(newRawToken, newExpiresAt, subject);
    }

    /**
     * Revokes the entire session family for the provided refresh token. Silent no-op if the token
     * is not found.
     */
    @Transactional
    public void revokeSession(String rawToken, RevocationReason reason) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        String tokenHash = secureTokenGenerator.sha256Hex(rawToken.trim());
        refreshTokenRepository
                .findByTokenHash(tokenHash)
                .ifPresent(
                        token -> {
                            refreshTokenRepository.revokeByFamilyId(
                                    token.getFamilyId(), reason, clock.instant());
                        });
    }

    private RefreshToken buildTokenEntity(
            SessionSubject subject, UUID familyId, String tokenHash, Instant expiresAt) {
        if (subject instanceof SessionSubject.UserSession userSession) {
            return RefreshToken.builder()
                    .familyId(familyId)
                    .tokenHash(tokenHash)
                    .user(userRepository.getReferenceById(userSession.userId()))
                    .app(appRepository.getReferenceById(userSession.appId()))
                    .tenant(tenantRepository.getReferenceById(userSession.tenantId()))
                    .client(clientRepository.getReferenceById(userSession.clientId()))
                    .expiresAt(expiresAt)
                    .build();
        } else if (subject instanceof SessionSubject.AppManagerSession managerSession) {
            return RefreshToken.builder()
                    .familyId(familyId)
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
            return new SessionSubject.UserSession(
                    token.getUser().getId(),
                    token.getApp().getId(),
                    token.getTenant().getId(),
                    token.getClient().getId());
        } else if (token.getAppManager() != null) {
            return new SessionSubject.AppManagerSession(token.getAppManager().getId());
        }
        throw new IllegalStateException(
                "RefreshToken has neither user nor appManager: " + token.getId());
    }
}
