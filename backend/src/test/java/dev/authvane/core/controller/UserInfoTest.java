package dev.authvane.core.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.authvane.core.model.*;
import dev.authvane.core.repository.*;
import dev.authvane.core.service.AccessTokenIssuerService;
import dev.authvane.core.service.PasswordService;
import dev.authvane.core.service.SigningKeyService;
import dev.authvane.core.support.IntegrationTest;
import java.time.Instant;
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
class UserInfoTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AppRepository appRepository;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private PasswordService passwordService;
    @Autowired private SigningKeyService signingKeyService;
    @Autowired private AccessTokenIssuerService accessTokenIssuerService;

    private record Fixture(App app, Tenant tenant, Client client, User user, String rawPassword) {}

    private Fixture createFixture() {
        App app =
                appRepository.save(
                        App.builder()
                                .slug("oidc-ui-" + UUID.randomUUID().toString().substring(0, 8))
                                .name("OIDC UI App")
                                .status(AppStatus.ACTIVE)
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
                                .build());

        String rawPassword = "Password123!";
        User user =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("ui-" + UUID.randomUUID() + "@example.com")
                                .firstName("Ada")
                                .lastName("Lovelace")
                                .passwordHash(passwordService.hash(rawPassword))
                                .status(UserStatus.ACTIVE)
                                .emailVerifiedAt(Instant.now())
                                .build());

        return new Fixture(app, tenant, client, user, rawPassword);
    }

    private JsonNode loginWithScope(Fixture f, String scope) throws Exception {
        Map<String, Object> payload =
                scope != null
                        ? Map.of(
                                "grantType",
                                "password",
                                "clientId",
                                f.client.getClientId(),
                                "email",
                                f.user.getEmail(),
                                "password",
                                f.rawPassword,
                                "scope",
                                scope)
                        : Map.of(
                                "grantType",
                                "password",
                                "clientId",
                                f.client.getClientId(),
                                "email",
                                f.user.getEmail(),
                                "password",
                                f.rawPassword);

        MvcResult result =
                mockMvc.perform(
                                post("/v1/" + f.app.getSlug() + "/auth/token")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(payload)))
                        .andExpect(status().isOk())
                        .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    @Test
    void returnsClaimsMatchingGrantedScopesOnGetAndPostAndReadsLiveDbState() throws Exception {
        Fixture f = createFixture();
        String accessToken = loginWithScope(f, "openid email profile").get("accessToken").asText();

        mockMvc.perform(
                        get("/v1/" + f.app.getSlug() + "/account/userinfo")
                                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sub").value(f.user.getId().toString()))
                .andExpect(jsonPath("$.tenant_id").value(f.tenant.getId().toString()))
                .andExpect(jsonPath("$.email").value(f.user.getEmail()))
                .andExpect(jsonPath("$.email_verified").value(true))
                .andExpect(jsonPath("$.name").value("Ada Lovelace"))
                .andExpect(jsonPath("$.given_name").value("Ada"))
                .andExpect(jsonPath("$.family_name").value("Lovelace"));

        // Update user's name in DB and verify POST returns updated live values with the same token
        User reloaded = userRepository.findById(f.user.getId()).orElseThrow();
        reloaded.setFirstName("Augusta");
        reloaded.setLastName("King");
        userRepository.saveAndFlush(reloaded);

        mockMvc.perform(
                        post("/v1/" + f.app.getSlug() + "/account/userinfo")
                                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Augusta King"))
                .andExpect(jsonPath("$.given_name").value("Augusta"))
                .andExpect(jsonPath("$.family_name").value("King"));
    }

    @Test
    void openidOnlyScopeOmitsEmailAndProfileClaims() throws Exception {
        Fixture f = createFixture();
        String accessToken = loginWithScope(f, "openid").get("accessToken").asText();

        mockMvc.perform(
                        get("/v1/" + f.app.getSlug() + "/account/userinfo")
                                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sub").value(f.user.getId().toString()))
                .andExpect(jsonPath("$.tenant_id").value(f.tenant.getId().toString()))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.email_verified").doesNotExist())
                .andExpect(jsonPath("$.name").doesNotExist());
    }

    @Test
    void accessTokenWithoutOpenidScopeReturns403InsufficientScope() throws Exception {
        Fixture f = createFixture();
        String accessToken = loginWithScope(f, null).get("accessToken").asText();

        mockMvc.perform(
                        get("/v1/" + f.app.getSlug() + "/account/userinfo")
                                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("insufficient_scope"));
    }

    @Test
    void rejectsPlatformTokenOtherAppTokenIdTokenAndDisabledUserWith401() throws Exception {
        Fixture f = createFixture();
        Fixture otherApp = createFixture();

        JsonNode tokens = loginWithScope(f, "openid email");
        String accessToken = tokens.get("accessToken").asText();
        String idToken = tokens.get("idToken").asText();
        String otherAppToken = loginWithScope(otherApp, "openid").get("accessToken").asText();

        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-ui-" + UUID.randomUUID() + "@example.com")
                                .firstName("Mgr")
                                .lastName("User")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        String platformToken = accessTokenIssuerService.issueForAppManager(manager).tokenValue();

        // ID token -> 401
        mockMvc.perform(
                        get("/v1/" + f.app.getSlug() + "/account/userinfo")
                                .header("Authorization", "Bearer " + idToken))
                .andExpect(status().isUnauthorized());

        // Platform token -> 401
        mockMvc.perform(
                        get("/v1/" + f.app.getSlug() + "/account/userinfo")
                                .header("Authorization", "Bearer " + platformToken))
                .andExpect(status().isUnauthorized());

        // Other app token -> 401
        mockMvc.perform(
                        get("/v1/" + f.app.getSlug() + "/account/userinfo")
                                .header("Authorization", "Bearer " + otherAppToken))
                .andExpect(status().isUnauthorized());

        // Disabled user -> 401
        User reloaded = userRepository.findById(f.user.getId()).orElseThrow();
        reloaded.setStatus(UserStatus.DISABLED);
        userRepository.saveAndFlush(reloaded);

        mockMvc.perform(
                        get("/v1/" + f.app.getSlug() + "/account/userinfo")
                                .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());
    }
}
