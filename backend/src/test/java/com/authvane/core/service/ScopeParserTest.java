package com.authvane.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ScopeParserTest {

    private final ScopeParser parser = new ScopeParser();

    @Test
    void nullAndBlankReturnEmptySetAndNullFormat() {
        assertThat(parser.parse(null)).isEmpty();
        assertThat(parser.parse("")).isEmpty();
        assertThat(parser.parse("   ")).isEmpty();
        assertThat(parser.format(Set.of())).isNull();
        assertThat(parser.format(null)).isNull();
    }

    @Test
    void parsesSingleAndCombinedScopesInCanonicalOrder() {
        Set<OidcScope> openidOnly = parser.parse("openid");
        assertThat(openidOnly).containsExactly(OidcScope.OPENID);
        assertThat(parser.format(openidOnly)).isEqualTo("openid");

        Set<OidcScope> reversed = parser.parse("profile email openid");
        assertThat(reversed).containsExactly(OidcScope.OPENID, OidcScope.EMAIL, OidcScope.PROFILE);
        assertThat(parser.format(reversed)).isEqualTo("openid email profile");
    }

    @Test
    void deduplicatesRepeatedScopesAndExtraWhitespace() {
        Set<OidcScope> parsed = parser.parse("  email   openid   email  profile  openid  ");
        assertThat(parsed).containsExactly(OidcScope.OPENID, OidcScope.EMAIL, OidcScope.PROFILE);
        assertThat(parser.format(parsed)).isEqualTo("openid email profile");
    }

    @ParameterizedTest
    @ValueSource(strings = {"email", "profile", "email profile", "profile email"})
    void rejectsEmailOrProfileWithoutOpenid(String rawScope) {
        assertThatThrownBy(() -> parser.parse(rawScope))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_SCOPE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"openid phone", "openid address", "offline_access", "OPENID"})
    void rejectsUnknownScopes(String rawScope) {
        assertThatThrownBy(() -> parser.parse(rawScope))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_SCOPE);
    }

    @Test
    void rejectsScopeExceedingMaxLength() {
        String tooLong = "openid" + " ".repeat(195);
        assertThat(tooLong.length()).isGreaterThan(200);
        assertThatThrownBy(() -> parser.parse(tooLong))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_SCOPE);
    }

    @Test
    void acceptsScopeAtMaxLength() {
        String exactly200 = "openid" + " ".repeat(194);
        assertThat(exactly200.length()).isEqualTo(200);
        assertThat(parser.parse(exactly200)).containsExactly(OidcScope.OPENID);
    }
}
