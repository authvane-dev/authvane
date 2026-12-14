package dev.authvane.core.service.impl;

import dev.authvane.core.model.User;
import dev.authvane.core.service.OidcClaimsService;
import dev.authvane.core.service.OidcScope;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class OidcClaimsServiceImpl implements OidcClaimsService {

    @Override
    public Map<String, Object> claimsFor(User user, Set<OidcScope> scopes) {
        Map<String, Object> claims = new LinkedHashMap<>();
        if (user.getTenant() != null && user.getTenant().getId() != null) {
            claims.put("tenant_id", user.getTenant().getId().toString());
        }
        if (scopes == null || scopes.isEmpty()) {
            return Collections.unmodifiableMap(claims);
        }

        if (scopes.contains(OidcScope.EMAIL)) {
            if (user.getEmail() != null && !user.getEmail().isBlank()) {
                claims.put("email", user.getEmail());
            }
            claims.put("email_verified", user.getEmailVerifiedAt() != null);
        }

        if (scopes.contains(OidcScope.PROFILE)) {
            String givenName = normalizeBlank(user.getFirstName());
            String familyName = normalizeBlank(user.getLastName());
            String fullName = buildFullName(givenName, familyName);
            if (fullName != null) {
                claims.put("name", fullName);
            }
            if (givenName != null) {
                claims.put("given_name", givenName);
            }
            if (familyName != null) {
                claims.put("family_name", familyName);
            }
        }

        return Collections.unmodifiableMap(claims);
    }

    private static String normalizeBlank(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String buildFullName(String givenName, String familyName) {
        if (givenName != null && familyName != null) {
            return givenName + " " + familyName;
        }
        return givenName != null ? givenName : familyName;
    }
}
