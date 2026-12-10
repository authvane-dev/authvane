package com.authvane.core.service;

import static org.junit.jupiter.api.Assertions.*;

import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.AuditEvent;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.IdentityProvider;
import com.authvane.core.model.IdentityProviderType;
import com.authvane.core.model.Role;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.TenantStatus;
import com.authvane.core.model.User;
import com.authvane.core.model.UserIdentity;
import com.authvane.core.model.UserStatus;
import com.authvane.core.model.VerificationToken;
import com.authvane.core.model.VerificationTokenType;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.AuditEventRepository;
import com.authvane.core.repository.IdentityProviderRepository;
import com.authvane.core.repository.RoleRepository;
import com.authvane.core.repository.TenantRepository;
import com.authvane.core.repository.UserIdentityRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.repository.UserRoleRepository;
import com.authvane.core.repository.VerificationTokenRepository;
import com.authvane.core.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class FederatedAccountResolverTest {

    @Autowired private FederatedAccountResolver resolver;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private IdentityProviderRepository identityProviderRepository;
    @Autowired private KeyEncryptionService keyEncryptionService;
    @Autowired private UserRepository userRepository;
    @Autowired private UserIdentityRepository userIdentityRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private VerificationTokenService verificationTokenService;
    @Autowired private VerificationTokenRepository verificationTokenRepository;
    @Autowired private AuditEventRepository auditEventRepository;
    @Autowired private PasswordService passwordService;
    @Autowired private SecureTokenService secureTokenService;

    private App app;
    private Tenant tenant;
    private Tenant noSelfRegTenant;
    private Role defaultRole;
    private IdentityProvider provider;

    @BeforeEach
    void setUp() {
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-res-" + UUID.randomUUID() + "@example.com")
                                .firstName("Owner")
                                .lastName("Resolver")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Resolver App",
                        "res-app-" + UUID.randomUUID().toString().substring(0, 8));

        tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .slug("acme-" + UUID.randomUUID().toString().substring(0, 6))
                                .name("Acme")
                                .status(TenantStatus.ACTIVE)
                                .selfRegistrationEnabled(true)
                                .build());

        defaultRole =
                roleRepository.save(
                        Role.builder()
                                .app(app)
                                .tenant(tenant)
                                .name("MEMBER")
                                .description("Default member")
                                .build());
        tenant.setDefaultRole(defaultRole);
        tenant = tenantRepository.save(tenant);

        noSelfRegTenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .slug("closed-" + UUID.randomUUID().toString().substring(0, 6))
                                .name("Closed")
                                .status(TenantStatus.ACTIVE)
                                .selfRegistrationEnabled(false)
                                .build());

        String encryptedSecret =
                keyEncryptionService.encrypt(
                        "provider-secret".getBytes(StandardCharsets.UTF_8),
                        "identity-provider:" + app.getId() + ":google");
        provider =
                identityProviderRepository.save(
                        IdentityProvider.builder()
                                .app(app)
                                .alias("google")
                                .displayName("Google")
                                .providerType(IdentityProviderType.GOOGLE)
                                .issuer("https://accounts.google.com")
                                .authorizationEndpoint(
                                        "https://accounts.google.com/o/oauth2/v2/auth")
                                .tokenEndpoint("https://oauth2.googleapis.com/token")
                                .jwksUri("https://www.googleapis.com/oauth2/v3/certs")
                                .clientId("google-client")
                                .clientSecretEncrypted(encryptedSecret)
                                .scopes("openid email profile")
                                .emailVerifiedClaim("email_verified")
                                .enabled(true)
                                .build());
    }

    @Test
    @DisplayName(
            "Rule 1: Existing (provider, subject) link signs in linked user even if email changed")
    void testRule1ExistingLinkBySubject() {
        User user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("original@example.com")
                                .status(UserStatus.ACTIVE)
                                .build());
        userIdentityRepository.save(
                UserIdentity.builder()
                        .user(user)
                        .app(app)
                        .identityProvider(provider)
                        .providerSubject("google-sub-1")
                        .build());

        User resolved =
                resolver.resolveOrCreateUser(
                        app,
                        provider,
                        new ExternalIdentity("google-sub-1", "changed@example.com", "Ada", "L"),
                        null);

        assertEquals(user.getId(), resolved.getId());
    }

    @Test
    @DisplayName(
            "Rule 2: Existing ACTIVE user with password rejects with account_exists_use_password")
    void testRule2ActivePasswordAccountRejected() {
        userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email("haspass@example.com")
                        .passwordHash(passwordService.hash("SecretPass123!"))
                        .status(UserStatus.ACTIVE)
                        .build());

        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () ->
                                resolver.resolveOrCreateUser(
                                        app,
                                        provider,
                                        new ExternalIdentity(
                                                "new-sub", "HasPass@example.com", "Ada", "L"),
                                        tenant.getSlug()));

        assertEquals(ErrorCode.ACCOUNT_EXISTS_USE_PASSWORD, ex.getErrorCode());
    }

    @Test
    @DisplayName(
            "Rule 3: Existing PENDING_VERIFICATION user links, clears password, activates, and invalidates verification token")
    void testRule3PendingVerificationUserActivatedAndTokensInvalidated() {
        User pending =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("pending@example.com")
                                .passwordHash(passwordService.hash("HijackerPass123!"))
                                .status(UserStatus.PENDING_VERIFICATION)
                                .build());

        String rawVerifyToken =
                verificationTokenService.issue(
                        VerificationTokenType.EMAIL_VERIFICATION,
                        new VerificationOwner.UserOwner(pending.getId()));

        User resolved =
                resolver.resolveOrCreateUser(
                        app,
                        provider,
                        new ExternalIdentity(
                                "pending-sub", "pending@example.com", "Ada", "Lovelace"),
                        null);

        assertEquals(pending.getId(), resolved.getId());
        User reloaded = userRepository.findById(pending.getId()).orElseThrow();
        assertEquals(UserStatus.ACTIVE, reloaded.getStatus());
        assertNull(reloaded.getPasswordHash());
        assertNotNull(reloaded.getEmailVerifiedAt());

        VerificationToken vt =
                verificationTokenRepository
                        .findByTokenHash(secureTokenService.sha256Hex(rawVerifyToken))
                        .orElseThrow();
        assertNotNull(vt.getUsedAt());

        assertTrue(
                userIdentityRepository
                        .findByIdentityProviderIdAndProviderSubject(provider.getId(), "pending-sub")
                        .isPresent());
        assertIdentityLinkedAudit(pending.getId(), false);
    }

    @Test
    @DisplayName(
            "Rule 4: Existing INVITED user activates, links identity, and invalidates invitation token")
    void testRule4InvitedUserAcceptedAndTokensInvalidated() {
        User invited =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("invited@example.com")
                                .status(UserStatus.INVITED)
                                .build());

        String rawInviteToken =
                verificationTokenService.issue(
                        VerificationTokenType.INVITATION,
                        new VerificationOwner.UserOwner(invited.getId()));

        User resolved =
                resolver.resolveOrCreateUser(
                        app,
                        provider,
                        new ExternalIdentity(
                                "invited-sub", "invited@example.com", "Grace", "Hopper"),
                        null);

        assertEquals(invited.getId(), resolved.getId());
        User reloaded = userRepository.findById(invited.getId()).orElseThrow();
        assertEquals(UserStatus.ACTIVE, reloaded.getStatus());
        assertNull(reloaded.getPasswordHash());
        assertNotNull(reloaded.getEmailVerifiedAt());

        VerificationToken vt =
                verificationTokenRepository
                        .findByTokenHash(secureTokenService.sha256Hex(rawInviteToken))
                        .orElseThrow();
        assertNotNull(vt.getUsedAt());
        assertIdentityLinkedAudit(invited.getId(), false);
    }

    @Test
    @DisplayName(
            "Rule 5: New user requires tenant_slug, checks self-registration, creates ACTIVE passwordless user with default role and IDENTITY_LINKED(userCreated=true)")
    void testRule5NewUserRegistrationAndMissingTenantSlug() {
        ApiException missingTenantEx =
                assertThrows(
                        ApiException.class,
                        () ->
                                resolver.resolveOrCreateUser(
                                        app,
                                        provider,
                                        new ExternalIdentity(
                                                "new-sub-1",
                                                "brandnew@example.com",
                                                "Linus",
                                                "Torvalds"),
                                        null));
        assertEquals(ErrorCode.REGISTRATION_REQUIRED, missingTenantEx.getErrorCode());

        ApiException closedEx =
                assertThrows(
                        ApiException.class,
                        () ->
                                resolver.resolveOrCreateUser(
                                        app,
                                        provider,
                                        new ExternalIdentity(
                                                "new-sub-2",
                                                "brandnew@example.com",
                                                "Linus",
                                                "Torvalds"),
                                        noSelfRegTenant.getSlug()));
        assertEquals(ErrorCode.SELF_REGISTRATION_DISABLED, closedEx.getErrorCode());

        User created =
                resolver.resolveOrCreateUser(
                        app,
                        provider,
                        new ExternalIdentity(
                                "new-sub-3", "BrandNew@example.com", "Linus", "Torvalds"),
                        tenant.getSlug());

        assertEquals("brandnew@example.com", created.getEmail());
        assertEquals(UserStatus.ACTIVE, created.getStatus());
        assertNull(created.getPasswordHash());
        assertEquals("Linus", created.getFirstName());
        assertEquals("Torvalds", created.getLastName());
        assertNotNull(created.getEmailVerifiedAt());
        assertEquals(List.of("MEMBER"), userRoleRepository.findRoleNamesByUserId(created.getId()));
        assertTrue(
                userIdentityRepository
                        .findByIdentityProviderIdAndProviderSubject(provider.getId(), "new-sub-3")
                        .isPresent());
        assertIdentityLinkedAudit(created.getId(), true);
    }

    @Test
    @DisplayName("Rule 6: DISABLED user or INACTIVE tenant fails with account_disabled")
    void testRule6DisabledUserOrInactiveTenantRejected() {
        User disabledUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("disabled@example.com")
                                .status(UserStatus.DISABLED)
                                .build());

        ApiException disabledEx =
                assertThrows(
                        ApiException.class,
                        () ->
                                resolver.resolveOrCreateUser(
                                        app,
                                        provider,
                                        new ExternalIdentity(
                                                "dis-sub", "disabled@example.com", "A", "B"),
                                        null));
        assertEquals(ErrorCode.ACCOUNT_DISABLED, disabledEx.getErrorCode());

        Tenant inactiveTenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .slug("inactive-" + UUID.randomUUID().toString().substring(0, 6))
                                .name("Inactive")
                                .status(TenantStatus.INACTIVE)
                                .selfRegistrationEnabled(true)
                                .build());
        User userInInactiveTenant =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(inactiveTenant)
                                .email("inactivet@example.com")
                                .status(UserStatus.ACTIVE)
                                .build());
        userIdentityRepository.save(
                UserIdentity.builder()
                        .user(userInInactiveTenant)
                        .app(app)
                        .identityProvider(provider)
                        .providerSubject("inactive-t-sub")
                        .build());

        ApiException inactiveTenantEx =
                assertThrows(
                        ApiException.class,
                        () ->
                                resolver.resolveOrCreateUser(
                                        app,
                                        provider,
                                        new ExternalIdentity(
                                                "inactive-t-sub",
                                                "inactivet@example.com",
                                                "A",
                                                "B"),
                                        null));
        assertEquals(ErrorCode.ACCOUNT_DISABLED, inactiveTenantEx.getErrorCode());
    }

    private void assertIdentityLinkedAudit(UUID userId, boolean expectedUserCreated) {
        List<AuditEvent> events = auditEventRepository.findByAppIdOrderByCreatedAtDesc(app.getId());
        AuditEvent linked =
                events.stream()
                        .filter(
                                e ->
                                        AuditEventType.IDENTITY_LINKED
                                                        .name()
                                                        .equals(e.getEventType())
                                                && userId.equals(e.getTargetId()))
                        .findFirst()
                        .orElseThrow(
                                () ->
                                        new AssertionError(
                                                "Expected IDENTITY_LINKED audit event for "
                                                        + userId));
        assertEquals(expectedUserCreated, linked.getDetails().get("userCreated"));
    }
}
