package dev.authvane.core.controller;

import dev.authvane.core.config.security.AppUserPrincipal;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AppStatus;
import dev.authvane.core.model.TenantStatus;
import dev.authvane.core.model.User;
import dev.authvane.core.model.UserStatus;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.repository.UserRepository;
import dev.authvane.core.service.OidcClaimsService;
import dev.authvane.core.service.OidcScope;
import dev.authvane.core.service.ScopeParser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/{appSlug}/account/userinfo")
@RequiredArgsConstructor
@Tag(name = "OIDC UserInfo", description = "OpenID Connect UserInfo endpoint for app users")
public class UserInfoController {

    private final AppRepository appRepository;
    private final UserRepository userRepository;
    private final ScopeParser scopeParser;
    private final OidcClaimsService oidcClaimsService;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Get current app user OIDC claims (GET)")
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> getUserInfo(
            @PathVariable String appSlug, Authentication authentication) {
        return ResponseEntity.ok(resolveUserInfo(appSlug, authentication));
    }

    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Get current app user OIDC claims (POST)")
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> postUserInfo(
            @PathVariable String appSlug, Authentication authentication) {
        return ResponseEntity.ok(resolveUserInfo(appSlug, authentication));
    }

    private Map<String, Object> resolveUserInfo(String appSlug, Authentication authentication) {
        App app =
                appRepository
                        .findBySlug(appSlug)
                        .filter(a -> a.getStatus() == AppStatus.ACTIVE)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.UNAUTHORIZED,
                                                "Valid app user token required"));

        if (authentication == null
                || !(authentication.getPrincipal() instanceof AppUserPrincipal principal)
                || !(authentication.getCredentials() instanceof Jwt jwt)
                || !app.getId().equals(principal.appId())) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Valid app user token required");
        }

        Set<OidcScope> scopes = parseTokenScopes(jwt.getClaimAsString("scope"));
        if (!scopes.contains(OidcScope.OPENID)) {
            throw new ApiException(
                    ErrorCode.INSUFFICIENT_SCOPE, "Access token requires the openid scope");
        }

        // Read live user state from the database so profile updates and revocations take effect
        User user =
                userRepository
                        .findByIdWithAppAndTenant(principal.userId())
                        .filter(u -> app.getId().equals(u.getApp().getId()))
                        .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                        .filter(
                                u ->
                                        u.getTenant() != null
                                                && u.getTenant().getStatus() == TenantStatus.ACTIVE)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.UNAUTHORIZED,
                                                "User account or tenant is not active"));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("sub", user.getId().toString());
        response.putAll(oidcClaimsService.claimsFor(user, scopes));
        return response;
    }

    private Set<OidcScope> parseTokenScopes(String rawScope) {
        if (rawScope == null || rawScope.isBlank()) {
            return Set.of();
        }
        try {
            return scopeParser.parse(rawScope);
        } catch (ApiException ex) {
            return Set.of();
        }
    }
}
