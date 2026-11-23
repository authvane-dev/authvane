package com.company.brehon.service;

import static org.junit.jupiter.api.Assertions.*;

import com.company.brehon.model.*;
import com.company.brehon.repository.*;
import com.company.brehon.support.IntegrationTest;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.SignedJWT;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class AccessTokenIssuerTest {

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    @Autowired private SigningKeyService signingKeyService;

    @Autowired private AppRepository appRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    private App createApp(String slug) {
        App app =
                appRepository.save(
                        App.builder()
                                .slug(slug)
                                .name("App " + slug)
                                .status(AppStatus.ACTIVE)
                                .build());
        signingKeyService.createActiveKey(app.getId());
        return app;
    }

    private Tenant createTenant(App app) {
        return tenantRepository.save(
                Tenant.builder()
                        .app(app)
                        .slug("tenant-" + UUID.randomUUID())
                        .name("Test Tenant")
                        .status(TenantStatus.ACTIVE)
                        .build());
    }

    private Client createClient(App app) {
        return clientRepository.save(
                Client.builder()
                        .app(app)
                        .clientId("client-" + UUID.randomUUID())
                        .clientType(ClientType.PUBLIC)
                        .name("Test Client")
                        .status(ClientStatus.ACTIVE)
                        .build());
    }

    private User createUser(App app, Tenant tenant) {
        return userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email("user-" + UUID.randomUUID() + "@example.com")
                        .passwordHash("argon2id$dummy")
                        .status(UserStatus.ACTIVE)
                        .build());
    }

    @Test
    @DisplayName(
            "User token is valid, verified with published JWKS, and contains all required claims and headers")
    void testIssueForUserValidAndVerified() throws Exception {
        App app = createApp("user-token-app-" + UUID.randomUUID());
        Tenant tenant = createTenant(app);
        Client client = createClient(app);
        User user = createUser(app, tenant);
        List<String> roles = List.of("ADMIN", "MEMBER");

        IssuedAccessToken issued = accessTokenIssuer.issueForUser(user, app, tenant, client, roles);
        assertNotNull(issued);
        assertNotNull(issued.tokenValue());
        assertEquals(600, issued.expiresInSeconds()); // 10 minutes default

        SignedJWT parsed = SignedJWT.parse(issued.tokenValue());

        // Header checks
        assertEquals("RS256", parsed.getHeader().getAlgorithm().getName());
        assertEquals("at+jwt", parsed.getHeader().getType().getType());
        assertNotNull(parsed.getHeader().getKeyID());

        // Claims checks
        assertEquals(user.getId().toString(), parsed.getJWTClaimsSet().getSubject());
        assertEquals(client.getClientId(), parsed.getJWTClaimsSet().getAudience().get(0));
        assertTrue(parsed.getJWTClaimsSet().getIssuer().endsWith("/" + app.getSlug()));
        assertNotNull(parsed.getJWTClaimsSet().getIssueTime());
        assertNotNull(parsed.getJWTClaimsSet().getExpirationTime());
        assertNotNull(parsed.getJWTClaimsSet().getJWTID());
        assertEquals(client.getClientId(), parsed.getJWTClaimsSet().getStringClaim("client_id"));
        assertEquals(app.getId().toString(), parsed.getJWTClaimsSet().getStringClaim("app_id"));
        assertEquals(
                tenant.getId().toString(), parsed.getJWTClaimsSet().getStringClaim("tenant_id"));
        assertEquals(roles, parsed.getJWTClaimsSet().getStringListClaim("roles"));

        // Verify with published key
        List<RSAKey> published = signingKeyService.getPublishedKeys(app.getId());
        RSAKey matchingPub =
                published.stream()
                        .filter(k -> k.getKeyID().equals(parsed.getHeader().getKeyID()))
                        .findFirst()
                        .orElseThrow();

        assertTrue(parsed.verify(new RSASSAVerifier(matchingPub.toRSAPublicKey())));
    }

    @Test
    @DisplayName("Token issued for App A cannot be verified with App B's key")
    void testTokenCannotBeVerifiedWithDifferentAppKey() throws Exception {
        App appA = createApp("app-a-" + UUID.randomUUID());
        App appB = createApp("app-b-" + UUID.randomUUID());
        Tenant tenantA = createTenant(appA);
        Client clientA = createClient(appA);
        User userA = createUser(appA, tenantA);

        IssuedAccessToken issuedA =
                accessTokenIssuer.issueForUser(userA, appA, tenantA, clientA, List.of());
        SignedJWT parsedA = SignedJWT.parse(issuedA.tokenValue());

        List<RSAKey> publishedB = signingKeyService.getPublishedKeys(appB.getId());
        assertFalse(publishedB.isEmpty());

        for (RSAKey keyB : publishedB) {
            assertFalse(parsedA.verify(new RSASSAVerifier(keyB.toRSAPublicKey())));
        }
    }

    @Test
    @DisplayName("Platform token does not carry client_id, app_id, tenant_id, or roles")
    void testPlatformTokenClaims() throws Exception {
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("manager-" + UUID.randomUUID() + "@example.com")
                                .firstName("Platform")
                                .lastName("Manager")
                                .passwordHash("argon2id$dummy")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        IssuedAccessToken issued = accessTokenIssuer.issueForAppManager(manager);
        SignedJWT parsed = SignedJWT.parse(issued.tokenValue());

        assertEquals("at+jwt", parsed.getHeader().getType().getType());
        assertEquals(manager.getId().toString(), parsed.getJWTClaimsSet().getSubject());
        assertTrue(parsed.getJWTClaimsSet().getIssuer().endsWith("/platform"));
        assertEquals("brehon-console", parsed.getJWTClaimsSet().getAudience().get(0));

        assertNull(parsed.getJWTClaimsSet().getClaim("client_id"));
        assertNull(parsed.getJWTClaimsSet().getClaim("app_id"));
        assertNull(parsed.getJWTClaimsSet().getClaim("tenant_id"));
        assertNull(parsed.getJWTClaimsSet().getClaim("roles"));
        assertNull(parsed.getJWTClaimsSet().getClaim("role_ids"));

        // Verify with platform published key
        List<RSAKey> publishedPlatform = signingKeyService.getPublishedKeys(null);
        RSAKey matchingPub =
                publishedPlatform.stream()
                        .filter(k -> k.getKeyID().equals(parsed.getHeader().getKeyID()))
                        .findFirst()
                        .orElseThrow();
        assertTrue(parsed.verify(new RSASSAVerifier(matchingPub.toRSAPublicKey())));
    }

    @Test
    @DisplayName("User token includes sorted role_ids claim when roles are assigned")
    void testUserTokenIncludesSortedRoleIds() throws Exception {
        App app = createApp("user-role-ids-app-" + UUID.randomUUID());
        Tenant tenant = createTenant(app);
        Client client = createClient(app);
        User user = createUser(app, tenant);

        Role roleB =
                roleRepository.save(Role.builder().app(app).tenant(tenant).name("ROLE_B").build());
        Role roleA =
                roleRepository.save(Role.builder().app(app).tenant(tenant).name("ROLE_A").build());

        userRoleRepository.save(new UserRole(user, roleB, tenant));
        userRoleRepository.save(new UserRole(user, roleA, tenant));

        IssuedAccessToken issued =
                accessTokenIssuer.issueForUser(
                        user, app, tenant, client, List.of("ROLE_B", "ROLE_A"));
        SignedJWT parsed = SignedJWT.parse(issued.tokenValue());

        List<String> roleIdsClaim = parsed.getJWTClaimsSet().getStringListClaim("role_ids");
        assertNotNull(roleIdsClaim);
        assertEquals(2, roleIdsClaim.size());

        List<String> expectedSortedIds =
                List.of(roleA.getId().toString(), roleB.getId().toString()).stream()
                        .sorted()
                        .toList();
        assertEquals(expectedSortedIds, roleIdsClaim);
    }

    @Test
    @DisplayName("User token contains empty role_ids claim when no roles are assigned")
    void testUserTokenContainsEmptyRoleIdsWhenNoRoles() throws Exception {
        App app = createApp("user-no-roles-app-" + UUID.randomUUID());
        Tenant tenant = createTenant(app);
        Client client = createClient(app);
        User user = createUser(app, tenant);

        IssuedAccessToken issued =
                accessTokenIssuer.issueForUser(user, app, tenant, client, List.of());
        SignedJWT parsed = SignedJWT.parse(issued.tokenValue());

        List<String> roleIdsClaim = parsed.getJWTClaimsSet().getStringListClaim("role_ids");
        assertNotNull(roleIdsClaim);
        assertTrue(roleIdsClaim.isEmpty());
    }
}
