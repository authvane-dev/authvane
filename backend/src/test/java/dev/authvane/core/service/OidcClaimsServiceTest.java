package dev.authvane.core.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.authvane.core.model.Tenant;
import dev.authvane.core.model.User;
import dev.authvane.core.service.impl.OidcClaimsServiceImpl;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OidcClaimsServiceTest {

    private final OidcClaimsService service = new OidcClaimsServiceImpl();

    private User buildUser(
            UUID tenantId, String email, Instant verifiedAt, String firstName, String lastName) {
        Tenant tenant = Tenant.builder().id(tenantId).build();
        return User.builder()
                .id(UUID.randomUUID())
                .tenant(tenant)
                .email(email)
                .emailVerifiedAt(verifiedAt)
                .firstName(firstName)
                .lastName(lastName)
                .build();
    }

    @Test
    void openidOnlyReturnsOnlyTenantId() {
        UUID tenantId = UUID.randomUUID();
        User user = buildUser(tenantId, "ada@example.com", Instant.now(), "Ada", "Lovelace");

        Map<String, Object> claims = service.claimsFor(user, Set.of(OidcScope.OPENID));

        assertThat(claims).containsExactly(Map.entry("tenant_id", tenantId.toString()));
    }

    @Test
    void emailScopeReturnsEmailAndVerificationStatus() {
        UUID tenantId = UUID.randomUUID();
        User verified = buildUser(tenantId, "ada@example.com", Instant.now(), "Ada", "Lovelace");
        User unverified = buildUser(tenantId, "grace@example.com", null, "Grace", "Hopper");

        assertThat(service.claimsFor(verified, Set.of(OidcScope.OPENID, OidcScope.EMAIL)))
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of(
                                "tenant_id",
                                tenantId.toString(),
                                "email",
                                "ada@example.com",
                                "email_verified",
                                true));

        assertThat(service.claimsFor(unverified, Set.of(OidcScope.OPENID, OidcScope.EMAIL)))
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of(
                                "tenant_id",
                                tenantId.toString(),
                                "email",
                                "grace@example.com",
                                "email_verified",
                                false));
    }

    @Test
    void profileScopeBuildsNameFromNonBlankFieldsAndOmitsBlankOnes() {
        UUID tenantId = UUID.randomUUID();

        User full = buildUser(tenantId, "a@example.com", null, "Ada", "Lovelace");
        assertThat(service.claimsFor(full, Set.of(OidcScope.OPENID, OidcScope.PROFILE)))
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of(
                                "tenant_id", tenantId.toString(),
                                "name", "Ada Lovelace",
                                "given_name", "Ada",
                                "family_name", "Lovelace"));

        User givenOnly = buildUser(tenantId, "a@example.com", null, "Ada", "   ");
        assertThat(service.claimsFor(givenOnly, Set.of(OidcScope.OPENID, OidcScope.PROFILE)))
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of(
                                "tenant_id", tenantId.toString(),
                                "name", "Ada",
                                "given_name", "Ada"));

        User familyOnly = buildUser(tenantId, "a@example.com", null, null, "Lovelace");
        assertThat(service.claimsFor(familyOnly, Set.of(OidcScope.OPENID, OidcScope.PROFILE)))
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of(
                                "tenant_id", tenantId.toString(),
                                "name", "Lovelace",
                                "family_name", "Lovelace"));

        User neither = buildUser(tenantId, "a@example.com", null, "", null);
        assertThat(service.claimsFor(neither, Set.of(OidcScope.OPENID, OidcScope.PROFILE)))
                .containsExactly(Map.entry("tenant_id", tenantId.toString()));
    }

    @Test
    void allScopesCombineEmailAndProfileClaims() {
        UUID tenantId = UUID.randomUUID();
        User user = buildUser(tenantId, "ada@example.com", Instant.now(), "Ada", "Lovelace");

        Map<String, Object> claims =
                service.claimsFor(
                        user, Set.of(OidcScope.OPENID, OidcScope.EMAIL, OidcScope.PROFILE));

        assertThat(claims)
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of(
                                "tenant_id", tenantId.toString(),
                                "email", "ada@example.com",
                                "email_verified", true,
                                "name", "Ada Lovelace",
                                "given_name", "Ada",
                                "family_name", "Lovelace"));
    }
}
