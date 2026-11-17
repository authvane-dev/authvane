package com.company.uaa.config.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.*;
import com.company.uaa.repository.*;
import com.company.uaa.service.client.ConsoleClients;
import com.company.uaa.service.crypto.SigningKeyService;
import com.company.uaa.service.token.AccessTokenIssuerService;
import com.company.uaa.service.token.IssuedAccessToken;
import com.company.uaa.service.token.IssuerUriService;
import com.company.uaa.support.IntegrationTest;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class ManagementApiAuthenticationTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private AppRepository appRepository;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    @Autowired private SigningKeyService signingKeyService;

    @Autowired private IssuerUriService issuerUris;

    @Autowired private com.company.uaa.service.app.AppIssuerStatusService appIssuerStatusService;

    private App app;
    private Tenant tenant;
    private Client client;
    private User user;
    private AppManager appManager;

    @BeforeEach
    void setUp() {
        appManager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("manager-" + UUID.randomUUID() + "@example.com")
                                .firstName("John")
                                .lastName("Manager")
                                .passwordHash("argon2-hash")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app =
                appRepository.save(
                        App.builder()
                                .slug("mgmt-app-" + UUID.randomUUID())
                                .name("Management Test App")
                                .status(AppStatus.ACTIVE)
                                .build());

        signingKeyService.createActiveKey(app.getId());

        tenant =
                tenantRepository.save(
                        Tenant.builder()
                                .app(app)
                                .slug("default-tenant-" + UUID.randomUUID())
                                .name("Default Tenant")
                                .status(TenantStatus.ACTIVE)
                                .build());

        client =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId(ConsoleClients.forApp(app.getSlug()))
                                .clientType(ClientType.PUBLIC)
                                .name("Console Client")
                                .status(ClientStatus.ACTIVE)
                                .builtIn(true)
                                .build());

        user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("user-" + UUID.randomUUID() + "@example.com")
                                .firstName("Jane")
                                .lastName("User")
                                .passwordHash("argon2-hash")
                                .status(UserStatus.ACTIVE)
                                .build());
    }

    @Test
    @DisplayName("Request without token returns 401 Unauthorized")
    void testRequestWithoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.type").value("http://localhost:8080/problems/unauthorized"))
                .andExpect(jsonPath("$.code").value("unauthorized"));
    }

    @Test
    @DisplayName("Request with valid platform token returns 200 with AppManagerPrincipal")
    void testPlatformTokenReturns200WithAppManager() throws Exception {
        IssuedAccessToken token = accessTokenIssuer.issueForAppManager(appManager);

        mockMvc.perform(
                        get("/api/v1/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.tokenValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.principalType").value("APP_MANAGER"))
                .andExpect(jsonPath("$.id").value(appManager.getId().toString()));
    }

    @Test
    @DisplayName("Request with valid app token returns 200 with AppUserPrincipal")
    void testAppUserTokenReturns200WithAppUser() throws Exception {
        IssuedAccessToken token =
                accessTokenIssuer.issueForUser(user, app, tenant, client, List.of("ROLE_ADMIN"));

        mockMvc.perform(
                        get("/api/v1/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.tokenValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.principalType").value("USER"))
                .andExpect(jsonPath("$.id").value(user.getId().toString()))
                .andExpect(jsonPath("$.appId").value(app.getId().toString()))
                .andExpect(jsonPath("$.tenantId").value(tenant.getId().toString()));
    }

    @Test
    @DisplayName("Expired token returns 401")
    void testExpiredTokenReturns401() throws Exception {
        RSAKey rsaKey = signingKeyService.getActiveSigningKey(app.getId());
        Instant now = Instant.now();

        JWSHeader header =
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .type(AccessTokenIssuerService.ACCESS_TOKEN_TYPE)
                        .keyID(rsaKey.getKeyID())
                        .build();

        JWTClaimsSet claims =
                new JWTClaimsSet.Builder()
                        .issuer(issuerUris.forApp(app.getSlug()))
                        .subject(user.getId().toString())
                        .audience(client.getClientId())
                        .issueTime(Date.from(now.minus(2, ChronoUnit.HOURS)))
                        .expirationTime(Date.from(now.minus(1, ChronoUnit.HOURS)))
                        .jwtID(UUID.randomUUID().toString())
                        .claim("client_id", client.getClientId())
                        .claim("app_id", app.getId().toString())
                        .claim("tenant_id", tenant.getId().toString())
                        .build();

        SignedJWT signedJWT = new SignedJWT(header, claims);
        signedJWT.sign(new RSASSASigner(rsaKey.toRSAPrivateKey()));
        String token = signedJWT.serialize();

        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Token with wrong typ returns 401")
    void testWrongTypeTokenReturns401() throws Exception {
        RSAKey rsaKey = signingKeyService.getActiveSigningKey(app.getId());
        Instant now = Instant.now();

        JWSHeader header =
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .type(new JOSEObjectType("JWT")) // Should be at+jwt
                        .keyID(rsaKey.getKeyID())
                        .build();

        JWTClaimsSet claims =
                new JWTClaimsSet.Builder()
                        .issuer(issuerUris.forApp(app.getSlug()))
                        .subject(user.getId().toString())
                        .audience(client.getClientId())
                        .issueTime(Date.from(now))
                        .expirationTime(Date.from(now.plus(1, ChronoUnit.HOURS)))
                        .jwtID(UUID.randomUUID().toString())
                        .build();

        SignedJWT signedJWT = new SignedJWT(header, claims);
        signedJWT.sign(new RSASSASigner(rsaKey.toRSAPrivateKey()));
        String token = signedJWT.serialize();

        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Token from unknown issuer returns 401")
    void testUnknownIssuerReturns401() throws Exception {
        RSAKey rsaKey = signingKeyService.getActiveSigningKey(app.getId());
        Instant now = Instant.now();

        JWSHeader header =
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .type(AccessTokenIssuerService.ACCESS_TOKEN_TYPE)
                        .keyID(rsaKey.getKeyID())
                        .build();

        JWTClaimsSet claims =
                new JWTClaimsSet.Builder()
                        .issuer("https://unknown.issuer.com/auth")
                        .subject(user.getId().toString())
                        .audience(client.getClientId())
                        .issueTime(Date.from(now))
                        .expirationTime(Date.from(now.plus(1, ChronoUnit.HOURS)))
                        .jwtID(UUID.randomUUID().toString())
                        .build();

        SignedJWT signedJWT = new SignedJWT(header, claims);
        signedJWT.sign(new RSASSASigner(rsaKey.toRSAPrivateKey()));
        String token = signedJWT.serialize();

        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Token for DISABLED app returns 401")
    void testDisabledAppTokenReturns401() throws Exception {
        IssuedAccessToken token =
                accessTokenIssuer.issueForUser(user, app, tenant, client, List.of());

        // Disable app
        app.setStatus(AppStatus.DISABLED);
        appRepository.save(app);
        appIssuerStatusService.evict(app.getSlug());

        mockMvc.perform(
                        get("/api/v1/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.tokenValue()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Token signed with RETIRING key is still accepted (returns 200)")
    void testRetiringKeySignedTokenReturns200() throws Exception {
        IssuedAccessToken token =
                accessTokenIssuer.issueForUser(user, app, tenant, client, List.of());

        // Rotate key: previous active key becomes RETIRING
        signingKeyService.rotate(app.getId());

        mockMvc.perform(
                        get("/api/v1/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.tokenValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.principalType").value("USER"));
    }

    @Test
    @DisplayName("App token for non-console client is rejected with 401")
    void appTokenForNonConsoleClientIsRejected() throws Exception {
        Client nonConsoleClient =
                clientRepository.save(
                        Client.builder()
                                .app(app)
                                .clientId("product-client-" + UUID.randomUUID())
                                .clientType(ClientType.PUBLIC)
                                .name("Product Client")
                                .status(ClientStatus.ACTIVE)
                                .builtIn(false)
                                .build());

        IssuedAccessToken token =
                accessTokenIssuer.issueForUser(user, app, tenant, nonConsoleClient, List.of());

        mockMvc.perform(
                        get("/api/v1/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.tokenValue()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Platform token with wrong audience is rejected with 401")
    void platformTokenWithWrongAudienceIsRejected() throws Exception {
        RSAKey platformKey = signingKeyService.getActiveSigningKey(null);
        Instant now = Instant.now();

        JWSHeader header =
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .type(AccessTokenIssuerService.ACCESS_TOKEN_TYPE)
                        .keyID(platformKey.getKeyID())
                        .build();

        JWTClaimsSet claims =
                new JWTClaimsSet.Builder()
                        .issuer(issuerUris.forPlatform())
                        .subject(appManager.getId().toString())
                        .audience("other")
                        .issueTime(Date.from(now))
                        .expirationTime(Date.from(now.plus(1, ChronoUnit.HOURS)))
                        .jwtID(UUID.randomUUID().toString())
                        .build();

        SignedJWT signedJWT = new SignedJWT(header, claims);
        signedJWT.sign(new RSASSASigner(platformKey.toRSAPrivateKey()));
        String token = signedJWT.serialize();

        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Unauthorized response uses Problem Details format")
    void unauthorizedResponseUsesProblemFormat() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(
                        org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                                .string(
                                        HttpHeaders.CONTENT_TYPE,
                                        org.springframework.http.MediaType
                                                .APPLICATION_PROBLEM_JSON_VALUE))
                .andExpect(jsonPath("$.code").value("unauthorized"))
                .andExpect(jsonPath("$.type").value("http://localhost:8080/problems/unauthorized"))
                .andExpect(
                        jsonPath("$.detail")
                                .value(
                                        "Authentication is required or the access token is invalid"));
    }
}
