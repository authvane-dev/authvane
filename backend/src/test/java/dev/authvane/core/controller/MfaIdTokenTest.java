package dev.authvane.core.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import dev.authvane.core.model.*;
import dev.authvane.core.repository.*;
import dev.authvane.core.service.KeyEncryptionService;
import dev.authvane.core.service.MfaFactorService;
import dev.authvane.core.service.MfaOwner;
import dev.authvane.core.service.PasswordService;
import dev.authvane.core.service.SecureTokenService;
import dev.authvane.core.service.SigningKeyService;
import dev.authvane.core.service.TotpParameters;
import dev.authvane.core.service.TotpService;
import dev.authvane.core.service.support.Base32;
import dev.authvane.core.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class MfaIdTokenTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AppRepository appRepository;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private IdentityProviderRepository identityProviderRepository;
    @Autowired private FederatedLoginAttemptRepository attemptRepository;
    @Autowired private PasswordService passwordService;
    @Autowired private SigningKeyService signingKeyService;
    @Autowired private KeyEncryptionService keyEncryptionService;
    @Autowired private SecureTokenService secureTokenService;
    @Autowired private MfaFactorService mfaFactorService;
    @Autowired private TotpService totpService;
    @Autowired private Clock clock;

    private record Fixture(App app, Tenant tenant, Client client, User user, String rawPassword) {}

    private Fixture createFixture(MfaPolicy policy) {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("oidc-mfa-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("OIDC MFA App")
                                .status(AppStatus.ACTIVE)
                                .mfaPolicy(policy)
                                .build());
        signingKeyService.createActiveKey(app.getId());

        Tenant tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .slug("t-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("Tenant")
                                .status(TenantStatus.ACTIVE)
                                .build());

        Client client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("web-" + UUID.randomUUID().toString().substring(0, 8))
                                .clientType(ClientType.PUBLIC)
                                .name("Web Client")
                                .status(ClientStatus.ACTIVE)
                                .allowedOrigins(List.of("https://spa.example.com"))
                                .allowedRedirectUris(List.of("https://spa.example.com/callback"))
                                .build());

        String rawPassword = "Password123!";
        User user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("mfa-oidc-" + UUID.randomUUID() + "@example.com")
                                .firstName("Alan")
                                .lastName("Turing")
                                .passwordHash(passwordService.hash(rawPassword))
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());

        return new Fixture(app, tenant, client, user, rawPassword);
    }

    private String generateCode(String base32Secret, String algorithm, int digits, int period) {
        TotpParameters params = new TotpParameters(algorithm, digits, Duration.ofSeconds(period));
        long step = clock.instant().getEpochSecond() / period;
        return totpService.generate(params, Base32.decode(base32Secret), step);
    }

    @Test
    void passwordGrantWithActiveMfaCarriesScopeAndNonceThroughTotpAndRecoveryCode()
            throws Exception {
        Fixture f = createFixture(MfaPolicy.OPTIONAL);
        MfaOwner owner = new MfaOwner.UserOwner(f.app.getId(), f.user.getId());
        MfaFactorService.MfaSetupResult setup =
                mfaFactorService.startSetup(owner, MfaPolicy.OPTIONAL);
        String confirmCode =
                generateCode(setup.secret(), setup.algorithm(), setup.digits(), setup.period());
        List<String> recoveryCodes = mfaFactorService.confirm(owner, confirmCode);

        // 1. Recovery code path
        String loginBody =
                objectMapper.writeValueAsString(
                        Map.of(
                                "grantType",
                                "password",
                                "clientId",
                                f.client.getClientId(),
                                "email",
                                f.user.getEmail(),
                                "password",
                                f.rawPassword,
                                "scope",
                                "openid email profile",
                                "nonce",
                                "mfa-rc-nonce"));

        MvcResult challengeResult =
                mockMvc.perform(
                                post("/v1/" + f.app.getSlug() + "/auth/token")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(loginBody))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.code").value("mfa_required"))
                        .andReturn();

        String mfaToken =
                objectMapper
                        .readTree(challengeResult.getResponse().getContentAsString())
                        .get("mfaToken")
                        .asText();

        String verifyBody =
                objectMapper.writeValueAsString(
                        Map.of(
                                "grantType",
                                "mfa_recovery_code",
                                "clientId",
                                f.client.getClientId(),
                                "mfaToken",
                                mfaToken,
                                "recoveryCode",
                                recoveryCodes.get(0)));

        MvcResult tokenResult =
                mockMvc.perform(
                                post("/v1/" + f.app.getSlug() + "/auth/token")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(verifyBody))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.idToken").isNotEmpty())
                        .andExpect(jsonPath("$.scope").value("openid email profile"))
                        .andReturn();

        JsonNode json = objectMapper.readTree(tokenResult.getResponse().getContentAsString());
        JWTClaimsSet idClaims = SignedJWT.parse(json.get("idToken").asText()).getJWTClaimsSet();
        assertThat(idClaims.getStringClaim("nonce")).isEqualTo("mfa-rc-nonce");
        assertThat(idClaims.getStringClaim("email")).isEqualTo(f.user.getEmail());
        assertThat(idClaims.getStringClaim("name")).isEqualTo("Alan Turing");
    }

    @Test
    void forcedMfaEnrollmentReturnsBothMfaRecoveryCodesAndIdToken() throws Exception {
        Fixture f = createFixture(MfaPolicy.REQUIRED);

        String loginBody =
                objectMapper.writeValueAsString(
                        Map.of(
                                "grantType",
                                "password",
                                "clientId",
                                f.client.getClientId(),
                                "email",
                                f.user.getEmail(),
                                "password",
                                f.rawPassword,
                                "scope",
                                "openid email",
                                "nonce",
                                "enroll-nonce-42"));

        MvcResult enrollChallenge =
                mockMvc.perform(
                                post("/v1/" + f.app.getSlug() + "/auth/token")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(loginBody))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.code").value("mfa_enrollment_required"))
                        .andReturn();

        String mfaToken =
                objectMapper
                        .readTree(enrollChallenge.getResponse().getContentAsString())
                        .get("mfaToken")
                        .asText();

        MvcResult setupResult =
                mockMvc.perform(
                                post("/v1/" + f.app.getSlug() + "/auth/mfa/totp/setup")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "clientId",
                                                                f.client.getClientId(),
                                                                "mfaToken",
                                                                mfaToken))))
                        .andExpect(status().isOk())
                        .andReturn();

        JsonNode setupJson = objectMapper.readTree(setupResult.getResponse().getContentAsString());
        String code =
                generateCode(
                        setupJson.get("secret").asText(),
                        setupJson.get("algorithm").asText(),
                        setupJson.get("digits").asInt(),
                        setupJson.get("period").asInt());

        MvcResult tokenResult =
                mockMvc.perform(
                                post("/v1/" + f.app.getSlug() + "/auth/token")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "grantType",
                                                                "mfa_otp",
                                                                "clientId",
                                                                f.client.getClientId(),
                                                                "mfaToken",
                                                                mfaToken,
                                                                "code",
                                                                code))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.mfaRecoveryCodes").isArray())
                        .andExpect(jsonPath("$.idToken").isNotEmpty())
                        .andExpect(jsonPath("$.scope").value("openid email"))
                        .andReturn();

        JsonNode json = objectMapper.readTree(tokenResult.getResponse().getContentAsString());
        JWTClaimsSet idClaims = SignedJWT.parse(json.get("idToken").asText()).getJWTClaimsSet();
        assertThat(idClaims.getStringClaim("nonce")).isEqualTo("enroll-nonce-42");
        assertThat(idClaims.getStringClaim("email")).isEqualTo(f.user.getEmail());
        assertThat(idClaims.getClaims()).doesNotContainKey("name");
    }

    @Test
    void federatedSignInWithActiveMfaCarriesScopeAndNonce() throws Exception {
        Fixture f = createFixture(MfaPolicy.OPTIONAL);
        MfaOwner owner = new MfaOwner.UserOwner(f.app.getId(), f.user.getId());
        MfaFactorService.MfaSetupResult setup =
                mfaFactorService.startSetup(owner, MfaPolicy.OPTIONAL);
        String confirmCode =
                generateCode(setup.secret(), setup.algorithm(), setup.digits(), setup.period());
        List<String> recoveryCodes = mfaFactorService.confirm(owner, confirmCode);

        String encryptedSecret =
                keyEncryptionService.encrypt(
                        "google-secret".getBytes(StandardCharsets.UTF_8),
                        "identity-provider:" + f.app.getId() + ":google");

        IdentityProvider provider =
                identityProviderRepository.save(
                        IdentityProvider.builder()
                                .app(f.app)
                                .alias("google")
                                .displayName("Google")
                                .providerType(IdentityProviderType.OIDC)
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

        String codeVerifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk-fed-mfa-oidc";
        String rawCode = "fed-mfa-code-" + UUID.randomUUID();
        String challenge =
                Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString(
                                MessageDigest.getInstance("SHA-256")
                                        .digest(codeVerifier.getBytes(StandardCharsets.US_ASCII)));

        attemptRepository.saveAndFlush(
                FederatedLoginAttempt.builder()
                        .app(f.app)
                        .identityProvider(provider)
                        .client(f.client)
                        .user(f.user)
                        .stateHash(secureTokenService.sha256Hex("state-" + UUID.randomUUID()))
                        .providerNonce("up-nonce")
                        .providerCodeVerifierEncrypted(
                                keyEncryptionService.encrypt(
                                        "up-verifier".getBytes(StandardCharsets.UTF_8),
                                        "federated-attempt:" + f.app.getId()))
                        .clientRedirectUri("https://spa.example.com/callback")
                        .clientState("client-state")
                        .clientCodeChallenge(challenge)
                        .status(FederatedLoginAttemptStatus.AUTHENTICATED)
                        .exchangeCodeHash(secureTokenService.sha256Hex(rawCode))
                        .exchangeExpiresAt(Instant.now().plusSeconds(120))
                        .expiresAt(Instant.now().plusSeconds(600))
                        .build());

        MvcResult challengeResult =
                mockMvc.perform(
                                post("/v1/" + f.app.getSlug() + "/auth/token")
                                        .header("Origin", "https://spa.example.com")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "grantType", "authorization_code",
                                                                "clientId", f.client.getClientId(),
                                                                "code", rawCode,
                                                                "codeVerifier", codeVerifier,
                                                                "redirectUri",
                                                                        "https://spa.example.com/callback",
                                                                "scope", "openid profile",
                                                                "nonce", "fed-mfa-nonce"))))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.code").value("mfa_required"))
                        .andReturn();

        String mfaToken =
                objectMapper
                        .readTree(challengeResult.getResponse().getContentAsString())
                        .get("mfaToken")
                        .asText();

        MvcResult tokenResult =
                mockMvc.perform(
                                post("/v1/" + f.app.getSlug() + "/auth/token")
                                        .header("Origin", "https://spa.example.com")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                objectMapper.writeValueAsString(
                                                        Map.of(
                                                                "grantType",
                                                                "mfa_recovery_code",
                                                                "clientId",
                                                                f.client.getClientId(),
                                                                "mfaToken",
                                                                mfaToken,
                                                                "recoveryCode",
                                                                recoveryCodes.get(0)))))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.idToken").isNotEmpty())
                        .andExpect(jsonPath("$.scope").value("openid profile"))
                        .andReturn();

        JsonNode json = objectMapper.readTree(tokenResult.getResponse().getContentAsString());
        JWTClaimsSet idClaims = SignedJWT.parse(json.get("idToken").asText()).getJWTClaimsSet();
        assertThat(idClaims.getStringClaim("nonce")).isEqualTo("fed-mfa-nonce");
        assertThat(idClaims.getStringClaim("name")).isEqualTo("Alan Turing");
    }
}
