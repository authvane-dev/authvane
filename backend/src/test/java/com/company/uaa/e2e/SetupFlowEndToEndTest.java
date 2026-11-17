package com.company.uaa.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.uaa.dto.auth.AcceptInvitationRequest;
import com.company.uaa.dto.auth.AppLoginRequest;
import com.company.uaa.dto.auth.AppRegisterRequest;
import com.company.uaa.dto.auth.TokenResponse;
import com.company.uaa.dto.auth.VerifyEmailRequest;
import com.company.uaa.dto.client.ClientCreatedResponse;
import com.company.uaa.dto.client.CreateClientRequest;
import com.company.uaa.dto.permission.PermissionResponse;
import com.company.uaa.dto.platform.PlatformLoginRequest;
import com.company.uaa.dto.platform.PlatformSignupRequest;
import com.company.uaa.dto.role.CreateRoleRequest;
import com.company.uaa.dto.role.RoleResponse;
import com.company.uaa.dto.roletemplate.CreateRoleTemplateRequest;
import com.company.uaa.dto.roletemplate.RoleTemplateResponse;
import com.company.uaa.dto.roletemplate.SetPermissionsRequest;
import com.company.uaa.dto.service.PermissionSyncItem;
import com.company.uaa.dto.service.PermissionSyncRequest;
import com.company.uaa.dto.service.RolePermissionsResponse;
import com.company.uaa.dto.tenant.CreateTenantRequest;
import com.company.uaa.dto.tenant.InviteTenantManagerRequest;
import com.company.uaa.dto.tenant.TenantResponse;
import com.company.uaa.dto.tenant.UpdateTenantSettingsRequest;
import com.company.uaa.model.enums.ClientType;
import com.company.uaa.service.mail.MailMessage;
import com.company.uaa.service.mail.MailService;
import com.company.uaa.service.ratelimit.RateLimiterService;
import com.company.uaa.support.IntegrationTest;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@IntegrationTest
@AutoConfigureMockMvc
class SetupFlowEndToEndTest {

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired private RateLimiterService rateLimiter;

    @MockitoBean private MailService mailSender;

    @BeforeEach
    void setUp() {
        rateLimiter.reset();
        reset(mailSender);
    }

    private String extractTokenFromMail(MailMessage message) {
        String url = (String) message.variables().get("actionUrl");
        if (url == null) {
            url = (String) message.variables().get("invitationUrl");
        }
        if (url != null && url.contains("#token=")) {
            return url.substring(url.indexOf("#token=") + 7);
        }
        throw new IllegalStateException("Token not found in mail message: " + message);
    }

    @Test
    @DisplayName("Complete End-to-End Setup Scenario (FDS 3.11 / Section 17.4)")
    void testCompleteSetupFlowEndToEnd() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String appSlug = "e2e-app-" + suffix;
        String managerEmail = "e2e-mgr-" + suffix + "@example.com";
        String managerPassword = "ManagerPassword123!";

        // =========================================================================
        // Step 1: App Manager signup, email verification, and login
        // =========================================================================
        PlatformSignupRequest signupReq =
                PlatformSignupRequest.builder()
                        .email(managerEmail)
                        .password(managerPassword)
                        .firstName("Alice")
                        .lastName("Manager")
                        .appName("E2E App " + suffix)
                        .appSlug(appSlug)
                        .build();

        mockMvc.perform(
                        post("/platform/auth/signup")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(signupReq)))
                .andExpect(status().isAccepted());

        ArgumentCaptor<MailMessage> mailCaptor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailSender, atLeastOnce()).send(mailCaptor.capture());
        MailMessage signupMail =
                mailCaptor.getAllValues().stream()
                        .filter(m -> m.to().equals(managerEmail))
                        .reduce((first, second) -> second)
                        .orElseThrow();
        String mgrVerifyToken = extractTokenFromMail(signupMail);

        // Verify email
        mockMvc.perform(
                        post("/platform/auth/verify-email")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new VerifyEmailRequest(mgrVerifyToken))))
                .andExpect(status().isNoContent());

        // Login as App Manager
        PlatformLoginRequest loginReq =
                PlatformLoginRequest.builder()
                        .email(managerEmail)
                        .password(managerPassword)
                        .build();

        MvcResult loginRes =
                mockMvc.perform(
                                post("/platform/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(loginReq)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.accessToken").isNotEmpty())
                        .andReturn();

        TokenResponse mgrTokens =
                objectMapper.readValue(
                        loginRes.getResponse().getContentAsString(), TokenResponse.class);
        String managerToken = mgrTokens.getAccessToken();

        // Get app details
        MvcResult appsRes =
                mockMvc.perform(
                                get("/api/v1/apps")
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + managerToken))
                        .andExpect(status().isOk())
                        .andReturn();
        JsonNode appsList = objectMapper.readTree(appsRes.getResponse().getContentAsString());
        assertThat(appsList.isArray()).isTrue();
        UUID appId = UUID.fromString(appsList.get(0).get("id").asText());

        // =========================================================================
        // Step 2: Add CONFIDENTIAL and PUBLIC clients to the app
        // =========================================================================
        // Confidential client
        CreateClientRequest confReq =
                CreateClientRequest.builder()
                        .name("Backend Service Client")
                        .clientType(ClientType.CONFIDENTIAL)
                        .build();

        MvcResult confRes =
                mockMvc.perform(
                                post("/api/v1/apps/{appId}/clients", appId)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(confReq)))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.clientSecret").isNotEmpty())
                        .andReturn();

        ClientCreatedResponse confClient =
                objectMapper.readValue(
                        confRes.getResponse().getContentAsString(), ClientCreatedResponse.class);
        String confClientId = confClient.getClientId();
        String confClientSecret = confClient.getClientSecret();

        // Public client
        CreateClientRequest pubReq =
                CreateClientRequest.builder()
                        .name("Public SPA Client")
                        .clientType(ClientType.PUBLIC)
                        .build();

        MvcResult pubRes =
                mockMvc.perform(
                                post("/api/v1/apps/{appId}/clients", appId)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(pubReq)))
                        .andExpect(status().isCreated())
                        .andReturn();

        ClientCreatedResponse pubClient =
                objectMapper.readValue(
                        pubRes.getResponse().getContentAsString(), ClientCreatedResponse.class);
        String pubClientId = pubClient.getClientId();

        // =========================================================================
        // Step 3: Sync permissions using the CONFIDENTIAL client
        // =========================================================================
        String basicAuth =
                "Basic "
                        + Base64.getEncoder()
                                .encodeToString(
                                        (confClientId + ":" + confClientSecret)
                                                .getBytes(StandardCharsets.UTF_8));

        PermissionSyncRequest syncReq =
                PermissionSyncRequest.builder()
                        .permissions(
                                List.of(
                                        PermissionSyncItem.builder()
                                                .name("documents:read")
                                                .group("documents")
                                                .description("Read documents")
                                                .build(),
                                        PermissionSyncItem.builder()
                                                .name("documents:write")
                                                .group("documents")
                                                .description("Write documents")
                                                .build()))
                        .build();

        mockMvc.perform(
                        put("/{appSlug}/service/permissions", appSlug)
                                .header(HttpHeaders.AUTHORIZATION, basicAuth)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(syncReq)))
                .andExpect(status().isOk());

        // Fetch permissions via management API to obtain permission IDs
        MvcResult permsRes =
                mockMvc.perform(
                                get("/api/v1/apps/{appId}/permissions", appId)
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + managerToken))
                        .andExpect(status().isOk())
                        .andReturn();

        List<PermissionResponse> perms =
                objectMapper.readValue(
                        permsRes.getResponse().getContentAsString(),
                        new TypeReference<List<PermissionResponse>>() {});
        PermissionResponse docReadPerm =
                perms.stream()
                        .filter(p -> p.getName().equals("documents:read"))
                        .findFirst()
                        .orElseThrow();
        PermissionResponse docWritePerm =
                perms.stream()
                        .filter(p -> p.getName().equals("documents:write"))
                        .findFirst()
                        .orElseThrow();

        // =========================================================================
        // Step 4: App Manager creates role template and assigns permissions
        // =========================================================================
        CreateRoleTemplateRequest tmplReq =
                CreateRoleTemplateRequest.builder()
                        .name("EDITOR")
                        .description("Editor template")
                        .build();

        MvcResult tmplRes =
                mockMvc.perform(
                                post("/api/v1/apps/{appId}/role-templates", appId)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(tmplReq)))
                        .andExpect(status().isCreated())
                        .andReturn();

        RoleTemplateResponse template =
                objectMapper.readValue(
                        tmplRes.getResponse().getContentAsString(), RoleTemplateResponse.class);

        // Assign permission to template
        mockMvc.perform(
                        put(
                                        "/api/v1/apps/{appId}/role-templates/{templateId}/permissions",
                                        appId,
                                        template.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new SetPermissionsRequest(
                                                        List.of(docReadPerm.getId())))))
                .andExpect(status().isOk());

        // =========================================================================
        // Step 5: App Manager creates tenant and verifies template role was copied
        // =========================================================================
        CreateTenantRequest tenantReq =
                CreateTenantRequest.builder().name("Tenant One").slug("tenant-one").build();

        MvcResult tenantRes =
                mockMvc.perform(
                                post("/api/v1/apps/{appId}/tenants", appId)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(tenantReq)))
                        .andExpect(status().isCreated())
                        .andReturn();

        TenantResponse tenant =
                objectMapper.readValue(
                        tenantRes.getResponse().getContentAsString(), TenantResponse.class);
        UUID tenantId = tenant.getId();

        // Verify copied template role in tenant
        MvcResult rolesRes =
                mockMvc.perform(
                                get(
                                                "/api/v1/apps/{appId}/tenants/{tenantId}/roles",
                                                appId,
                                                tenantId)
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + managerToken))
                        .andExpect(status().isOk())
                        .andReturn();

        List<RoleResponse> tenantRoles =
                objectMapper.readValue(
                        rolesRes.getResponse().getContentAsString(),
                        new TypeReference<List<RoleResponse>>() {});
        assertThat(tenantRoles.stream().anyMatch(r -> r.getName().equals("EDITOR"))).isTrue();

        // =========================================================================
        // Step 6: App Manager invites Tenant Manager; TM accepts & logs in with console client
        // =========================================================================
        String tmEmail = "tm-" + suffix + "@example.com";
        InviteTenantManagerRequest inviteTmReq =
                InviteTenantManagerRequest.builder()
                        .email(tmEmail)
                        .firstName("Bob")
                        .lastName("TM")
                        .build();

        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/tenant-managers",
                                        appId,
                                        tenantId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(inviteTmReq)))
                .andExpect(status().isCreated());

        verify(mailSender, atLeastOnce()).send(mailCaptor.capture());
        MailMessage tmInviteMail =
                mailCaptor.getAllValues().stream()
                        .filter(m -> m.to().equals(tmEmail))
                        .reduce((first, second) -> second)
                        .orElseThrow();
        String tmInviteToken = extractTokenFromMail(tmInviteMail);

        // TM accepts invite
        String tmPassword = "TmPassword123!";
        AcceptInvitationRequest tmAcceptReq =
                AcceptInvitationRequest.builder()
                        .token(tmInviteToken)
                        .password(tmPassword)
                        .firstName("Bob")
                        .lastName("TM")
                        .build();
        mockMvc.perform(
                        post("/{appSlug}/auth/invitation/accept", appSlug)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(tmAcceptReq)))
                .andExpect(status().isNoContent());

        // TM logs in using the console client
        AppLoginRequest tmLoginReq =
                AppLoginRequest.builder()
                        .email(tmEmail)
                        .password(tmPassword)
                        .clientId("console_" + appSlug)
                        .build();

        MvcResult tmLoginRes =
                mockMvc.perform(
                                post("/{appSlug}/auth/login", appSlug)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(tmLoginReq)))
                        .andExpect(status().isOk())
                        .andReturn();

        TokenResponse tmTokens =
                objectMapper.readValue(
                        tmLoginRes.getResponse().getContentAsString(), TokenResponse.class);
        String tmToken = tmTokens.getAccessToken();

        // =========================================================================
        // Step 7: Tenant Manager creates role, assigns permission, sets as default role
        // =========================================================================
        CreateRoleRequest createRoleReq =
                CreateRoleRequest.builder()
                        .name("CONTRIBUTOR")
                        .description("Contributor Role")
                        .build();

        MvcResult newRoleRes =
                mockMvc.perform(
                                post(
                                                "/api/v1/apps/{appId}/tenants/{tenantId}/roles",
                                                appId,
                                                tenantId)
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tmToken)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(createRoleReq)))
                        .andExpect(status().isCreated())
                        .andReturn();

        RoleResponse contributorRole =
                objectMapper.readValue(
                        newRoleRes.getResponse().getContentAsString(), RoleResponse.class);

        // TM assigns "documents:write" permission to CONTRIBUTOR role
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/roles/{roleId}/permissions/{permissionId}",
                                        appId,
                                        tenantId,
                                        contributorRole.getId(),
                                        docWritePerm.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tmToken))
                .andExpect(status().isNoContent());

        // TM enables self-registration and sets CONTRIBUTOR as default role
        UpdateTenantSettingsRequest settingsReq =
                UpdateTenantSettingsRequest.builder()
                        .selfRegistrationEnabled(true)
                        .defaultRoleId(contributorRole.getId())
                        .build();

        mockMvc.perform(
                        patch("/api/v1/apps/{appId}/tenants/{tenantId}/settings", appId, tenantId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tmToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(settingsReq)))
                .andExpect(status().isOk());

        // =========================================================================
        // Step 8: End User self-registers with PUBLIC client, verifies email, logs in
        // =========================================================================
        String userEmail = "enduser-" + suffix + "@example.com";
        String userPassword = "UserPassword123!";
        AppRegisterRequest regReq =
                AppRegisterRequest.builder()
                        .clientId(pubClientId)
                        .tenantSlug("tenant-one")
                        .email(userEmail)
                        .password(userPassword)
                        .firstName("Eve")
                        .lastName("EndUser")
                        .build();

        mockMvc.perform(
                        post("/{appSlug}/auth/register", appSlug)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(regReq)))
                .andExpect(status().isAccepted());

        verify(mailSender, atLeastOnce()).send(mailCaptor.capture());
        MailMessage userVerifyMail =
                mailCaptor.getAllValues().stream()
                        .filter(m -> m.to().equals(userEmail))
                        .reduce((first, second) -> second)
                        .orElseThrow();
        String userVerifyToken = extractTokenFromMail(userVerifyMail);

        // User verifies email
        mockMvc.perform(
                        post("/{appSlug}/auth/verify-email", appSlug)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        objectMapper.writeValueAsString(
                                                new VerifyEmailRequest(userVerifyToken))))
                .andExpect(status().isNoContent());

        // User logs in
        AppLoginRequest userLoginReq =
                AppLoginRequest.builder()
                        .email(userEmail)
                        .password(userPassword)
                        .clientId(pubClientId)
                        .build();

        MvcResult userLoginRes =
                mockMvc.perform(
                                post("/{appSlug}/auth/login", appSlug)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(userLoginReq)))
                        .andExpect(status().isOk())
                        .andReturn();

        TokenResponse userTokens =
                objectMapper.readValue(
                        userLoginRes.getResponse().getContentAsString(), TokenResponse.class);
        String userAccessToken = userTokens.getAccessToken();
        String userRefreshToken = userTokens.getRefreshToken();

        // =========================================================================
        // Step 9: Validate JWT against JWKS and check permission resolution
        // =========================================================================
        // Fetch JWKS
        MvcResult jwksRes =
                mockMvc.perform(get("/{appSlug}/.well-known/jwks.json", appSlug))
                        .andExpect(status().isOk())
                        .andReturn();

        JWKSet jwkSet = JWKSet.parse(jwksRes.getResponse().getContentAsString());
        SignedJWT signedJWT = SignedJWT.parse(userAccessToken);
        String kid = signedJWT.getHeader().getKeyID();
        JWK jwk = jwkSet.getKeyByKeyId(kid);
        assertThat(jwk).isNotNull();

        RSAKey rsaKey = (RSAKey) jwk;
        RSASSAVerifier verifier = new RSASSAVerifier(rsaKey.toRSAPublicKey());
        assertThat(signedJWT.verify(verifier)).isTrue();

        // Verify claims
        assertThat(signedJWT.getJWTClaimsSet().getSubject()).isNotEmpty();
        assertThat(signedJWT.getJWTClaimsSet().getStringClaim("app_id"))
                .isEqualTo(appId.toString());
        assertThat(signedJWT.getJWTClaimsSet().getStringClaim("tenant_id"))
                .isEqualTo(tenantId.toString());

        // Resolve role permissions using confidential client
        MvcResult rolePermRes =
                mockMvc.perform(
                                get("/{appSlug}/service/role-permissions", appSlug)
                                        .header(HttpHeaders.AUTHORIZATION, basicAuth)
                                        .param("roleIds", contributorRole.getId().toString()))
                        .andExpect(status().isOk())
                        .andReturn();

        RolePermissionsResponse resolvedPerms =
                objectMapper.readValue(
                        rolePermRes.getResponse().getContentAsString(),
                        RolePermissionsResponse.class);
        List<String> permNames = resolvedPerms.getRoles().get(contributorRole.getId());
        assertThat(permNames).contains("documents:write");

        // =========================================================================
        // Step 10: App Manager disables tenant; End User refresh is rejected
        // =========================================================================
        mockMvc.perform(
                        post("/api/v1/apps/{appId}/tenants/{tenantId}/disable", appId, tenantId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isNoContent());

        // End user refresh request must now fail
        mockMvc.perform(
                        post("/{appSlug}/auth/refresh", appSlug)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"refreshToken\":\""
                                                + userRefreshToken
                                                + "\",\"clientId\":\""
                                                + pubClientId
                                                + "\"}"))
                .andExpect(status().isUnauthorized());

        // =========================================================================
        // Step 11: Verify audit events recorded without credential leakage
        // =========================================================================
        MvcResult auditRes =
                mockMvc.perform(
                                get("/api/v1/apps/{appId}/audit-events", appId)
                                        .header(
                                                HttpHeaders.AUTHORIZATION,
                                                "Bearer " + managerToken))
                        .andExpect(status().isOk())
                        .andReturn();

        String auditJson = auditRes.getResponse().getContentAsString();
        JsonNode auditPage = objectMapper.readTree(auditJson);
        JsonNode auditItems = auditPage.has("content") ? auditPage.get("content") : auditPage;
        assertThat(auditItems.size()).isGreaterThanOrEqualTo(5);

        // Verify no credentials leaked in audit details
        String auditText = auditJson.toLowerCase();
        assertThat(auditText).doesNotContain(managerPassword.toLowerCase());
        assertThat(auditText).doesNotContain(userPassword.toLowerCase());
        assertThat(auditText).doesNotContain(tmPassword.toLowerCase());
        assertThat(auditText).doesNotContain(confClientSecret.toLowerCase());
    }
}
