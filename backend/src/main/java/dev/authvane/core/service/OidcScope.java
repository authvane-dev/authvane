package dev.authvane.core.service;

import java.util.Arrays;
import java.util.Optional;
import lombok.Getter;

/** Supported OpenID Connect scopes in canonical serialization order. */
@Getter
public enum OidcScope {
    OPENID("openid"),
    EMAIL("email"),
    PROFILE("profile");

    private final String value;

    OidcScope(String value) {
        this.value = value;
    }

    public static Optional<OidcScope> fromValue(String value) {
        return Arrays.stream(values()).filter(scope -> scope.value.equals(value)).findFirst();
    }
}
