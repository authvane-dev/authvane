package dev.authvane.core.service;

import dev.authvane.core.controller.ApiException;
import dev.authvane.core.controller.ErrorCode;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Parses, validates, and formats OpenID Connect scope strings. */
@Component
public class ScopeParser {

    public static final int MAX_SCOPE_LENGTH = 200;

    /**
     * Parses a space-delimited scope string into a canonical set of {@link OidcScope} values.
     * Returns an empty set when the input is {@code null} or blank.
     */
    public Set<OidcScope> parse(String rawScope) {
        if (rawScope == null || rawScope.isBlank()) {
            return Set.of();
        }
        if (rawScope.length() > MAX_SCOPE_LENGTH) {
            throw new ApiException(
                    ErrorCode.INVALID_SCOPE,
                    "Scope must not exceed " + MAX_SCOPE_LENGTH + " characters");
        }
        EnumSet<OidcScope> scopes = EnumSet.noneOf(OidcScope.class);
        for (String token : rawScope.trim().split("\\s+")) {
            OidcScope scope =
                    OidcScope.fromValue(token)
                            .orElseThrow(
                                    () ->
                                            new ApiException(
                                                    ErrorCode.INVALID_SCOPE,
                                                    "Unsupported scope: " + token));
            scopes.add(scope);
        }
        if (!scopes.contains(OidcScope.OPENID)) {
            throw new ApiException(
                    ErrorCode.INVALID_SCOPE,
                    "The openid scope is required when requesting email or profile");
        }
        return Collections.unmodifiableSet(scopes);
    }

    /**
     * Formats a set of scopes in canonical order ({@code openid email profile}), or {@code null} if
     * empty.
     */
    public String format(Set<OidcScope> scopes) {
        if (scopes == null || scopes.isEmpty()) {
            return null;
        }
        return Arrays.stream(OidcScope.values())
                .filter(scopes::contains)
                .map(OidcScope::getValue)
                .collect(Collectors.joining(" "));
    }
}
