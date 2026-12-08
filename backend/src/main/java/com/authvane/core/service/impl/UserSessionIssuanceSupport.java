package com.authvane.core.service.impl;

import com.authvane.core.config.AuthvaneProperties;
import com.authvane.core.dto.TokenResponse;
import com.authvane.core.model.App;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.AuditTargetType;
import com.authvane.core.model.Client;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.User;
import com.authvane.core.repository.RefreshTokenRepository;
import com.authvane.core.repository.UserRoleRepository;
import com.authvane.core.service.AccessTokenIssuerService;
import com.authvane.core.service.AuditEventService;
import com.authvane.core.service.IssuedAccessToken;
import com.authvane.core.service.RefreshTokenService;
import com.authvane.core.service.SecureTokenService;
import com.authvane.core.service.SessionSubject;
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
    private final AuditEventService auditEventService;
    private final AuthvaneProperties authvaneProperties;

    IssuedUserSession issueSession(
            User user,
            App app,
            Client client,
            UUID identityProviderId,
            String loginMethod,
            Map<String, Object> extraAuditDetails) {
        Tenant tenant = user.getTenant();
        List<String> roleNames = userRoleRepository.findRoleNamesByUserId(user.getId());

        String rawRefreshToken =
                refreshTokenService.startSession(
                        new SessionSubject.UserSession(
                                user.getId(),
                                app.getId(),
                                tenant.getId(),
                                client.getId(),
                                identityProviderId));

        UUID familyId =
                refreshTokenRepository
                        .findByTokenHash(secureTokenService.sha256Hex(rawRefreshToken))
                        .orElseThrow()
                        .getFamilyId();

        IssuedAccessToken accessToken =
                accessTokenIssuer.issueForUser(user, app, tenant, client, roleNames);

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
                new TokenResponse(
                        accessToken.tokenValue(),
                        rawRefreshToken,
                        "Bearer",
                        accessToken.expiresInSeconds(),
                        authvaneProperties.getTokens().getRefreshTokenTtl().toSeconds());

        return new IssuedUserSession(tokenResponse, familyId);
    }

    record IssuedUserSession(TokenResponse tokenResponse, UUID familyId) {}
}
