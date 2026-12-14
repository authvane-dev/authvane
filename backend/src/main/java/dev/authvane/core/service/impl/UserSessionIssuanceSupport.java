package dev.authvane.core.service.impl;

import dev.authvane.core.config.AuthvaneProperties;
import dev.authvane.core.dto.TokenResponse;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AuditEventType;
import dev.authvane.core.model.AuditTargetType;
import dev.authvane.core.model.Client;
import dev.authvane.core.model.RefreshToken;
import dev.authvane.core.model.Tenant;
import dev.authvane.core.model.User;
import dev.authvane.core.repository.RefreshTokenRepository;
import dev.authvane.core.repository.UserRoleRepository;
import dev.authvane.core.service.AccessTokenIssuerService;
import dev.authvane.core.service.AuditEventService;
import dev.authvane.core.service.IdTokenIssuerService;
import dev.authvane.core.service.IssuedAccessToken;
import dev.authvane.core.service.OidcSession;
import dev.authvane.core.service.RefreshTokenService;
import dev.authvane.core.service.ScopeParser;
import dev.authvane.core.service.SecureTokenService;
import dev.authvane.core.service.SessionSubject;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Shared token issuance and LOGIN_SUCCEEDED auditing for user sessions. */
@Component
@RequiredArgsConstructor
class UserSessionIssuanceSupport {

    private final UserRoleRepository userRoleRepository;
    private final RefreshTokenService refreshTokenService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final SecureTokenService secureTokenService;
    private final AccessTokenIssuerService accessTokenIssuer;
    private final IdTokenIssuerService idTokenIssuerService;
    private final ScopeParser scopeParser;
    private final AuditEventService auditEventService;
    private final AuthvaneProperties authvaneProperties;
    private final Clock clock;

    IssuedUserSession issueSession(
            User user,
            App app,
            Client client,
            UUID identityProviderId,
            String loginMethod,
            Map<String, Object> extraAuditDetails) {
        return issueSession(
                user,
                app,
                client,
                identityProviderId,
                loginMethod,
                extraAuditDetails,
                OidcSession.empty(clock.instant()));
    }

    IssuedUserSession issueSession(
            User user,
            App app,
            Client client,
            UUID identityProviderId,
            String loginMethod,
            Map<String, Object> extraAuditDetails,
            OidcSession oidcSession) {
        Tenant tenant = user.getTenant();
        List<String> roleNames = userRoleRepository.findRoleNamesByUserId(user.getId());

        OidcSession effectiveSession =
                oidcSession != null ? oidcSession : OidcSession.empty(clock.instant());
        String formattedScope = scopeParser.format(effectiveSession.scopes());

        String rawRefreshToken =
                refreshTokenService.startSession(
                        new SessionSubject.UserSession(
                                user.getId(),
                                app.getId(),
                                tenant.getId(),
                                client.getId(),
                                identityProviderId,
                                formattedScope));

        RefreshToken savedRefreshToken =
                refreshTokenRepository
                        .findByTokenHash(secureTokenService.sha256Hex(rawRefreshToken))
                        .orElseThrow();
        UUID familyId = savedRefreshToken.getFamilyId();

        IssuedAccessToken accessToken =
                accessTokenIssuer.issueForUser(
                        user, app, tenant, client, roleNames, formattedScope);

        OidcSession sessionWithAuthTime =
                new OidcSession(
                        effectiveSession.scopes(),
                        effectiveSession.nonce(),
                        savedRefreshToken.getSessionStartedAt());
        String idToken =
                idTokenIssuerService.issue(user, app, client, sessionWithAuthTime).orElse(null);

        Map<String, Object> details = new LinkedHashMap<>();
        if (extraAuditDetails != null) {
            details.putAll(extraAuditDetails);
        }
        details.put("method", loginMethod);

        auditEventService.recordInNewTransaction(
                app.getId(),
                tenant.getId(),
                AuditEventType.LOGIN_SUCCEEDED,
                AuditTargetType.USER,
                user.getId(),
                details);

        TokenResponse tokenResponse =
                TokenResponse.builder()
                        .accessToken(accessToken.tokenValue())
                        .refreshToken(rawRefreshToken)
                        .tokenType("Bearer")
                        .expiresIn(accessToken.expiresInSeconds())
                        .refreshExpiresIn(
                                authvaneProperties.getTokens().getRefreshTokenTtl().toSeconds())
                        .idToken(idToken)
                        .scope(formattedScope)
                        .build();

        return new IssuedUserSession(tokenResponse, familyId);
    }

    record IssuedUserSession(TokenResponse tokenResponse, UUID familyId) {}
}
