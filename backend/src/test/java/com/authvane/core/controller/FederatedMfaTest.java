package com.authvane.core.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.Client;
import com.authvane.core.model.ClientStatus;
import com.authvane.core.model.ClientType;
import com.authvane.core.model.FederatedLoginAttempt;
import com.authvane.core.model.FederatedLoginAttemptStatus;
import com.authvane.core.model.IdentityProvider;
import com.authvane.core.model.IdentityProviderType;
import com.authvane.core.model.MfaPolicy;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.ClientRepository;
import com.authvane.core.repository.FederatedLoginAttemptRepository;
import com.authvane.core.repository.IdentityProviderRepository;
import com.authvane.core.repository.RefreshTokenRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.MfaFactorService;
import com.authvane.core.service.MfaOwner;
import com.authvane.core.service.SecureTokenService;
import com.authvane.core.service.TenantProvisioningService;
import com.authvane.core.service.TotpParameters;
import com.authvane.core.service.TotpService;
import com.authvane.core.service.support.Base32;
import com.authvane.core.support.IntegrationTest;
import com.authvane.core.support.MutableClock;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class FederatedMfaTest {

    @TestConfiguration
    static class ClockConfig {
        @Bean
        @Primary
        public MutableClock mutableClock() {
            return new MutableClock(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        }
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private MutableClock clock;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private ClientRepository clientRepository;
    @Autowired private IdentityProviderRepository identityProviderRepository;
    @Autowired private FederatedLoginAttemptRepository attemptRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private MfaFactorService mfaFactorService;
    @Autowired private TotpService totpService;
    @Autowired private SecureTokenService secureTokenService;
    @Autowired private RefreshTokenRepository refreshTokenRepository;

    @BeforeEach
    void resetClock() {
        clock.setInstant(Instant.now().truncatedTo(ChronoUnit.SECONDS));
    }

    @Test
    void federatedSignInRequiresMfaPreservesProviderLogoutAndHandlesCodeReuse() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppManager manager =
                appManagerRepository.saveAndFlush(
                        AppManager.builder()
                                .email("fed-mfa-mgr-" + suffix + "@example.com")
                                .firstName("Fed")
                                .lastName("Owner")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        App app = appProvisioningService.createApp(manager.getId(), "Fed MFA", "fedmfa-" + suffix);
        Tenant tenant =
                tenantProvisioningService.createTenant(
                        app.getId(), "fedmfa-t-" + suffix, "Fed Tenant", false);
        String redirectUri = "https://client.example.com/callback";
        String postLogoutUri = "https://client.example.com/logged-out";
        Client client =
                clientRepository.saveAndFlush(
                        Client.builder()
                                .app(app)
                                .clientId("fed_web_" + suffix)
                                .name("Fed Web")
                                .clientType(ClientType.PUBLIC)
                                .status(ClientStatus.ACTIVE)
                                .allowedRedirectUris(List.of(redirectUri, postLogoutUri))
                                .build());
        IdentityProvider idp =
                identityProviderRepository.saveAndFlush(
                        IdentityProvider.builder()
                                .app(app)
                                .alias("google")
                                .displayName("Google")
                                .providerType(IdentityProviderType.OIDC)
                                .issuer("https://accounts.google.com")
                                .authorizationEndpoint(
                                        "https://accounts.google.com/o/oauth2/v2/auth")
                                .tokenEndpoint("https://oauth2.googleapis.com/token")
                                .jwksUri("https://www.googleapis.com/oauth2/v3/certs")
                                .endSessionEndpoint("https://accounts.google.com/logout")
                                .clientId("google-client-id")
                                .clientSecretEncrypted("encrypted")
                                .enabled(true)
                                .build());

        User user =
                userRepository.saveAndFlush(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("fed-mfa-user-" + suffix + "@example.com")
                                .status(UserStatus.ACTIVE)
                                .build());

        MfaOwner owner = new MfaOwner.UserOwner(app.getId(), user.getId());
        MfaFactorService.MfaSetupResult setup =
                mfaFactorService.startSetup(owner, MfaPolicy.OPTIONAL);
        mfaFactorService.confirm(owner, totpCode(setup.secret()));
        clock.advance(Duration.ofSeconds(30));

        String tokenEndpoint = "/v1/" + app.getSlug() + "/auth/token";
        String logoutEndpoint = "/v1/" + app.getSlug() + "/auth/logout";

        // Case 1: Reusing authorization code while MFA challenge is open consumes the challenge
        String codeVerifier1 = "verifier-1-" + suffix + "-padding-to-be-long-enough-43-chars";
        String rawCode1 = "auth-code-1-" + suffix;
        createAuthenticatedAttempt(app, idp, client, user, redirectUri, codeVerifier1, rawCode1);

        MvcResult res1 =
                mockMvc.perform(
                                post(tokenEndpoint)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"grantType\":\"authorization_code\",\"clientId\":\""
                                                        + client.getClientId()
                                                        + "\",\"code\":\""
                                                        + rawCode1
                                                        + "\",\"redirectUri\":\""
                                                        + redirectUri
                                                        + "\",\"codeVerifier\":\""
                                                        + codeVerifier1
                                                        + "\"}"))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.code").value("mfa_required"))
                        .andReturn();
        String mfaToken1 =
                objectMapper
                        .readTree(res1.getResponse().getContentAsString())
                        .get("mfaToken")
                        .asText();

        // Reuse rawCode1 while challenge is open -> invalid_grant and consumes challenge
        mockMvc.perform(
                        post(tokenEndpoint)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"grantType\":\"authorization_code\",\"clientId\":\""
                                                + client.getClientId()
                                                + "\",\"code\":\""
                                                + rawCode1
                                                + "\",\"redirectUri\":\""
                                                + redirectUri
                                                + "\",\"codeVerifier\":\""
                                                + codeVerifier1
                                                + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));

        // Now mfaToken1 is consumed -> rejected with invalid_grant
        mockMvc.perform(
                        post(tokenEndpoint)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"grantType\":\"mfa_otp\",\"clientId\":\""
                                                + client.getClientId()
                                                + "\",\"mfaToken\":\""
                                                + mfaToken1
                                                + "\",\"code\":\""
                                                + totpCode(setup.secret())
                                                + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_grant"));

        // Case 2: Complete federated MFA -> session carries provider (logout returns
        // providerLogoutUrl),
        // and reusing code after MFA revokes the new refresh token family!
        String codeVerifier2 = "verifier-2-" + suffix + "-padding-to-be-long-enough-43-chars";
        String rawCode2 = "auth-code-2-" + suffix;
        createAuthenticatedAttempt(app, idp, client, user, redirectUri, codeVerifier2, rawCode2);

        MvcResult res2 =
                mockMvc.perform(
                                post(tokenEndpoint)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"grantType\":\"authorization_code\",\"clientId\":\""
                                                        + client.getClientId()
                                                        + "\",\"code\":\""
                                                        + rawCode2
                                                        + "\",\"redirectUri\":\""
                                                        + redirectUri
                                                        + "\",\"codeVerifier\":\""
                                                        + codeVerifier2
                                                        + "\"}"))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.code").value("mfa_required"))
                        .andReturn();
        String mfaToken2 =
                objectMapper
                        .readTree(res2.getResponse().getContentAsString())
                        .get("mfaToken")
                        .asText();

        MvcResult mfaRes2 =
                mockMvc.perform(
                                post(tokenEndpoint)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"grantType\":\"mfa_otp\",\"clientId\":\""
                                                        + client.getClientId()
                                                        + "\",\"mfaToken\":\""
                                                        + mfaToken2
                                                        + "\",\"code\":\""
                                                        + totpCode(setup.secret())
                                                        + "\"}"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                        .andReturn();
        String refreshToken2 =
                objectMapper
                        .readTree(mfaRes2.getResponse().getContentAsString())
                        .get("refreshToken")
                        .asText();

        // Logout returns providerLogoutUrl (proving identityProvider was preserved!)
        mockMvc.perform(
                        post(logoutEndpoint)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"clientId\":\""
                                                + client.getClientId()
                                                + "\",\"refreshToken\":\""
                                                + refreshToken2
                                                + "\",\"postLogoutRedirectUri\":\""
                                                + postLogoutUri
                                                + "\"}"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.providerLogoutUrl")
                                .value(
                                        org.hamcrest.Matchers.startsWith(
                                                "https://accounts.google.com/logout")));

        // Case 3: Reusing code after MFA revokes the newly issued refresh token family
        clock.advance(Duration.ofSeconds(30));
        String codeVerifier3 = "verifier-3-" + suffix + "-padding-to-be-long-enough-43-chars";
        String rawCode3 = "auth-code-3-" + suffix;
        createAuthenticatedAttempt(app, idp, client, user, redirectUri, codeVerifier3, rawCode3);

        MvcResult res3 =
                mockMvc.perform(
                                post(tokenEndpoint)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"grantType\":\"authorization_code\",\"clientId\":\""
                                                        + client.getClientId()
                                                        + "\",\"code\":\""
                                                        + rawCode3
                                                        + "\",\"redirectUri\":\""
                                                        + redirectUri
                                                        + "\",\"codeVerifier\":\""
                                                        + codeVerifier3
                                                        + "\"}"))
                        .andExpect(status().isUnauthorized())
                        .andReturn();
        String mfaToken3 =
                objectMapper
                        .readTree(res3.getResponse().getContentAsString())
                        .get("mfaToken")
                        .asText();

        MvcResult mfaRes3 =
                mockMvc.perform(
                                post(tokenEndpoint)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"grantType\":\"mfa_otp\",\"clientId\":\""
                                                        + client.getClientId()
                                                        + "\",\"mfaToken\":\""
                                                        + mfaToken3
                                                        + "\",\"code\":\""
                                                        + totpCode(setup.secret())
                                                        + "\"}"))
                        .andExpect(status().isOk())
                        .andReturn();
        String refreshToken3 =
                objectMapper
                        .readTree(mfaRes3.getResponse().getContentAsString())
                        .get("refreshToken")
                        .asText();

        // Reuse rawCode3 -> revokes refreshToken3's family
        mockMvc.perform(
                        post(tokenEndpoint)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"grantType\":\"authorization_code\",\"clientId\":\""
                                                + client.getClientId()
                                                + "\",\"code\":\""
                                                + rawCode3
                                                + "\",\"redirectUri\":\""
                                                + redirectUri
                                                + "\",\"codeVerifier\":\""
                                                + codeVerifier3
                                                + "\"}"))
                .andExpect(status().isUnauthorized());

        assertThat(
                        refreshTokenRepository
                                .findByTokenHash(secureTokenService.sha256Hex(refreshToken3))
                                .orElseThrow()
                                .getRevokedAt())
                .isNotNull();
    }

    private void createAuthenticatedAttempt(
            App app,
            IdentityProvider idp,
            Client client,
            User user,
            String redirectUri,
            String codeVerifier,
            String rawCode)
            throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        String challenge =
                Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString(
                                digest.digest(codeVerifier.getBytes(StandardCharsets.US_ASCII)));
        Instant now = clock.instant();
        attemptRepository.saveAndFlush(
                FederatedLoginAttempt.builder()
                        .app(app)
                        .identityProvider(idp)
                        .client(client)
                        .user(user)
                        .stateHash(secureTokenService.sha256Hex("state-" + rawCode))
                        .providerNonce("nonce-" + rawCode)
                        .providerCodeVerifierEncrypted("enc-verifier")
                        .clientRedirectUri(redirectUri)
                        .clientState("client-state")
                        .clientCodeChallenge(challenge)
                        .status(FederatedLoginAttemptStatus.AUTHENTICATED)
                        .exchangeCodeHash(secureTokenService.sha256Hex(rawCode))
                        .expiresAt(now.plusSeconds(600))
                        .exchangeExpiresAt(now.plusSeconds(120))
                        .build());
    }

    private String totpCode(String base32Secret) {
        TotpParameters params = new TotpParameters("SHA1", 6, Duration.ofSeconds(30));
        long step = clock.instant().getEpochSecond() / 30L;
        return totpService.generate(params, Base32.decode(base32Secret), step);
    }
}
