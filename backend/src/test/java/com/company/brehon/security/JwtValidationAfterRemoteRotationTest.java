package com.company.brehon.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.brehon.config.BrehonProperties;
import com.company.brehon.model.AppManager;
import com.company.brehon.model.AppManagerStatus;
import com.company.brehon.repository.AppManagerRepository;
import com.company.brehon.repository.AppRepository;
import com.company.brehon.repository.SigningKeyRepository;
import com.company.brehon.repository.UserRoleRepository;
import com.company.brehon.service.AccessTokenIssuerService;
import com.company.brehon.service.AuditEventService;
import com.company.brehon.service.IssuedAccessToken;
import com.company.brehon.service.IssuerUriService;
import com.company.brehon.service.KeyEncryptionService;
import com.company.brehon.service.PasswordService;
import com.company.brehon.service.SigningKeyService;
import com.company.brehon.service.impl.AccessTokenIssuerServiceImpl;
import com.company.brehon.service.impl.SigningKeyServiceImpl;
import com.company.brehon.support.IntegrationTest;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
@AutoConfigureMockMvc
class JwtValidationAfterRemoteRotationTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private SigningKeyRepository signingKeyRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private AppRepository appRepository;

    @Autowired private KeyEncryptionService keyEncryptionService;

    @Autowired private AuditEventService auditEventService;

    @Autowired private SigningKeyService defaultSigningKeyService;

    @Autowired private IssuerUriService issuerUriService;

    @Autowired private BrehonProperties brehonProperties;

    @Autowired private PasswordService passwordService;

    @Autowired private Clock clock;

    @Autowired private TransactionTemplate transactionTemplate;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        defaultSigningKeyService.evictCaches(null);
    }

    @Test
    @DisplayName("Token signed with unseen kid rotated remotely is accepted on /api/v1/me")
    void tokenSignedWithUnseenKidIsAccepted() throws Exception {
        // 1. Fixture: AppManager
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-remote-" + UUID.randomUUID() + "@example.com")
                                .firstName("Remote")
                                .lastName("Mgr")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        // Prime the default Spring bean's platform cache
        defaultSigningKeyService.getActiveSigningKey(null);
        defaultSigningKeyService.getPublishedKeys(null);

        // 2. Second instance: separate SigningKeyServiceImpl instance with fresh empty caches
        SigningKeyService otherSigningKeyService =
                new SigningKeyServiceImpl(
                        signingKeyRepository,
                        appRepository,
                        keyEncryptionService,
                        auditEventService,
                        clock);

        // Rotate key using the second instance in a transaction
        transactionTemplate.execute(status -> otherSigningKeyService.rotate(null));

        // 3. Second instance token issuer
        AccessTokenIssuerService otherIssuer =
                new AccessTokenIssuerServiceImpl(
                        otherSigningKeyService,
                        issuerUriService,
                        brehonProperties,
                        clock,
                        userRoleRepository);

        IssuedAccessToken token = otherIssuer.issueForAppManager(manager);

        // 4. GET /api/v1/me with unseen kid succeeds (200 OK) because decoder forces reload
        mockMvc.perform(
                        get("/api/v1/me")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.tokenValue()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Token with completely unknown kid is rejected with 401")
    void tokenWithUnknownKidIsRejected() throws Exception {
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-unkid-" + UUID.randomUUID() + "@example.com")
                                .firstName("Unkid")
                                .lastName("Mgr")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        // Rotate in separate instance
        SigningKeyService otherSigningKeyService =
                new SigningKeyServiceImpl(
                        signingKeyRepository,
                        appRepository,
                        keyEncryptionService,
                        auditEventService,
                        clock);
        transactionTemplate.execute(status -> otherSigningKeyService.rotate(null));

        RSAKey activeKey = otherSigningKeyService.getActiveSigningKey(null);

        // Build token but with unknown random kid in header
        JWSHeader header =
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .keyID("unknown-kid-" + UUID.randomUUID())
                        .type(new com.nimbusds.jose.JOSEObjectType("at+jwt"))
                        .build();

        JWTClaimsSet claims =
                new JWTClaimsSet.Builder()
                        .issuer(issuerUriService.forPlatform())
                        .subject(manager.getId().toString())
                        .audience(AccessTokenIssuerService.PLATFORM_CONSOLE_AUDIENCE)
                        .issueTime(java.util.Date.from(clock.instant()))
                        .expirationTime(
                                java.util.Date.from(
                                        clock.instant()
                                                .plus(
                                                        brehonProperties
                                                                .getTokens()
                                                                .getAccessTokenTtl())))
                        .claim("email", manager.getEmail())
                        .claim("scope", "platform")
                        .build();

        SignedJWT forgedJwt = new SignedJWT(header, claims);
        forgedJwt.sign(new RSASSASigner(activeKey.toRSAPrivateKey()));

        mockMvc.perform(
                        get("/api/v1/me")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + forgedJwt.serialize()))
                .andExpect(status().isUnauthorized());
    }
}
