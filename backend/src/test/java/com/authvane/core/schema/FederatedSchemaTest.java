package com.authvane.core.schema;

import static org.junit.jupiter.api.Assertions.*;

import com.authvane.core.model.App;
import com.authvane.core.model.AppStatus;
import com.authvane.core.model.Client;
import com.authvane.core.model.ClientStatus;
import com.authvane.core.model.ClientType;
import com.authvane.core.model.FederatedLoginAttempt;
import com.authvane.core.model.FederatedLoginAttemptStatus;
import com.authvane.core.model.IdentityProvider;
import com.authvane.core.model.IdentityProviderType;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.TenantStatus;
import com.authvane.core.model.User;
import com.authvane.core.model.UserIdentity;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.AppRepository;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.FederatedLoginAttemptRepository;
import com.authvane.core.repository.IdentityProviderRepository;
import com.authvane.core.repository.TenantRepository;
import com.authvane.core.repository.UserIdentityRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.support.IntegrationTest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

@IntegrationTest
class FederatedSchemaTest {

    @Autowired private AppRepository appRepository;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private IdentityProviderRepository identityProviderRepository;
    @Autowired private UserIdentityRepository userIdentityRepository;
    @Autowired private FederatedLoginAttemptRepository federatedLoginAttemptRepository;

    private App createApp() {
        return appRepository.save(
                App.builder()
                        .slug("fed-app-" + UUID.randomUUID().toString().substring(0, 8))
                        .name("Federated App")
                        .status(AppStatus.ACTIVE)
                        .build());
    }

    private IdentityProvider buildProvider(App app, String alias, boolean enabled, String secret) {
        return IdentityProvider.builder()
                .app(app)
                .alias(alias)
                .displayName("Google")
                .providerType(IdentityProviderType.GOOGLE)
                .issuer("https://accounts.google.com")
                .authorizationEndpoint("https://accounts.google.com/o/oauth2/v2/auth")
                .tokenEndpoint("https://oauth2.googleapis.com/token")
                .jwksUri("https://www.googleapis.com/oauth2/v3/certs")
                .clientId("google-client-id")
                .clientSecretEncrypted(secret)
                .enabled(enabled)
                .build();
    }

    @Test
    @DisplayName("Identity provider enforces unique alias per app and secret when enabled")
    void identityProviderConstraints() {
        App app = createApp();

        // Enabled without secret violates check constraint
        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        identityProviderRepository.saveAndFlush(
                                buildProvider(app, "google", true, null)));

        // Disabled without secret is allowed
        IdentityProvider saved =
                identityProviderRepository.saveAndFlush(buildProvider(app, "google", false, null));
        assertNotNull(saved.getId());

        // Duplicate alias in same app fails
        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        identityProviderRepository.saveAndFlush(
                                buildProvider(app, "google", false, null)));
    }

    @Test
    @DisplayName(
            "User identity enforces unique subject per provider and one link per user/provider")
    void userIdentityConstraints() {
        App app = createApp();
        Tenant tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .slug("t-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Tenant")
                                .status(TenantStatus.ACTIVE)
                                .build());
        User user1 =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("u1-" + UUID.randomUUID() + "@example.com")
                                .status(UserStatus.ACTIVE)
                                .build());
        User user2 =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("u2-" + UUID.randomUUID() + "@example.com")
                                .status(UserStatus.ACTIVE)
                                .build());

        IdentityProvider provider =
                identityProviderRepository.saveAndFlush(
                        buildProvider(app, "google", true, "encrypted-secret"));

        userIdentityRepository.saveAndFlush(
                UserIdentity.builder()
                        .user(user1)
                        .app(app)
                        .identityProvider(provider)
                        .providerSubject("sub-123")
                        .build());

        // Same provider + subject for another user fails
        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        userIdentityRepository.saveAndFlush(
                                UserIdentity.builder()
                                        .user(user2)
                                        .app(app)
                                        .identityProvider(provider)
                                        .providerSubject("sub-123")
                                        .build()));

        // Same user + provider with different subject fails
        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        userIdentityRepository.saveAndFlush(
                                UserIdentity.builder()
                                        .user(user1)
                                        .app(app)
                                        .identityProvider(provider)
                                        .providerSubject("sub-456")
                                        .build()));
    }

    @Test
    @DisplayName("Client stores allowedRedirectUris and attempt persists with PENDING status")
    void clientRedirectUrisAndAttemptPersistence() {
        App app = createApp();
        Client client =
                clientRepository.saveAndFlush(
                        Client.builder()
                                .app(app)
                                .clientId("c-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("App Client")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .allowedRedirectUris(List.of("https://app.example.com/callback"))
                                .build());

        Client reloaded = clientRepository.findById(client.getId()).orElseThrow();
        assertEquals(
                List.of("https://app.example.com/callback"), reloaded.getAllowedRedirectUris());

        IdentityProvider provider =
                identityProviderRepository.saveAndFlush(
                        buildProvider(app, "google", true, "encrypted-secret"));

        FederatedLoginAttempt attempt =
                federatedLoginAttemptRepository.saveAndFlush(
                        FederatedLoginAttempt.builder()
                                .app(app)
                                .identityProvider(provider)
                                .client(client)
                                .stateHash("state-hash-" + UUID.randomUUID())
                                .providerNonce("nonce-1")
                                .providerCodeVerifierEncrypted("enc-verifier")
                                .clientRedirectUri("https://app.example.com/callback")
                                .clientState("client-state-1")
                                .clientCodeChallenge("challenge-1")
                                .status(FederatedLoginAttemptStatus.PENDING)
                                .expiresAt(Instant.now().plus(10, ChronoUnit.MINUTES))
                                .build());

        assertNotNull(attempt.getId());
        assertEquals(FederatedLoginAttemptStatus.PENDING, attempt.getStatus());
    }
}
