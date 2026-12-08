package com.authvane.core.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.authvane.core.model.*;
import com.authvane.core.model.BuiltInRoles;
import com.authvane.core.repository.*;
import com.authvane.core.service.AccessTokenIssuerService;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.IssuedAccessToken;
import com.authvane.core.service.TenantProvisioningService;
import com.authvane.core.support.IntegrationTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@IntegrationTest
@AutoConfigureMockMvc
class ManagementEndpointCoverageTest {

    // Explicit exception list for endpoints that do not belong to app/tenant management
    // /api/v1/me is a self-profile endpoint accessible by any valid authenticated principal.
    private static final Set<String> EXCLUDED_PATTERNS = Set.of("/api/v1/me");

    @Autowired private MockMvc mockMvc;

    @Autowired private ObjectMapper objectMapper;

    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Autowired private AppRepository appRepository;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private ClientRepository clientRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private PermissionRepository permissionRepository;

    @Autowired private RoleTemplateRepository roleTemplateRepository;

    @Autowired private AccessTokenIssuerService accessTokenIssuer;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private AppMembershipRepository appMembershipRepository;

    private App appA;
    private App appB;
    private Tenant tenantA1;
    private Tenant tenantA2;
    private Tenant tenantB1;

    private AppManager managerA;
    private AppManager managerB;

    private User tmB1;
    private User userA1;
    private Role roleA1;
    private Client clientA;
    private Client consoleClientB;
    private Permission permissionA;
    private RoleTemplate templateA;

    private String managerBToken;
    private String tmBToken;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        // 1. Create App A and primary manager A
        managerA =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-a-" + suffix + "@example.com")
                                .passwordHash("hashed")
                                .firstName("Manager")
                                .lastName("A")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        appA =
                appProvisioningService.createApp(
                        managerA.getId(), "App A " + suffix, "app-a-" + suffix);
        tenantA1 =
                tenantProvisioningService.createTenant(
                        appA.getId(), "tenant-a1-" + suffix, "Tenant A1 " + suffix, false);
        tenantA2 =
                tenantProvisioningService.createTenant(
                        appA.getId(), "tenant-a2-" + suffix, "Tenant A2 " + suffix, false);

        // 2. Create App B and primary manager B
        managerB =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("mgr-b-" + suffix + "@example.com")
                                .passwordHash("hashed")
                                .firstName("Manager")
                                .lastName("B")
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        appB =
                appProvisioningService.createApp(
                        managerB.getId(), "App B " + suffix, "app-b-" + suffix);
        tenantB1 =
                tenantProvisioningService.createTenant(
                        appB.getId(), "tenant-b1-" + suffix, "Tenant B1 " + suffix, false);

        // 3. User, Client, Role, Permission in App A
        userA1 =
                userRepository.save(
                        User.builder()
                                .app(appA)
                                .tenant(tenantA1)
                                .email("user-a1-" + suffix + "@example.com")
                                .passwordHash("hashed")
                                .firstName("User")
                                .lastName("A1")
                                .status(UserStatus.ACTIVE)
                                .build());

        roleA1 =
                roleRepository.save(
                        Role.builder()
                                .app(appA)
                                .tenant(tenantA1)
                                .name("VIEWER_" + suffix)
                                .description("Viewer role")
                                .build());

        userRoleRepository.save(new UserRole(userA1, roleA1, tenantA1));

        clientA =
                clientRepository.save(
                        Client.builder()
                                .app(appA)
                                .clientId("client_a_" + suffix)
                                .name("Client A")
                                .clientType(ClientType.CONFIDENTIAL)
                                .clientSecretHash("hash")
                                .status(ClientStatus.ACTIVE)
                                .build());

        permissionA =
                permissionRepository.save(
                        Permission.builder()
                                .app(appA)
                                .groupName("test")
                                .name("perm:test:" + suffix)
                                .description("Test perm")
                                .build());

        templateA =
                roleTemplateRepository.save(
                        RoleTemplate.builder()
                                .app(appA)
                                .name("TMPL_" + suffix)
                                .description("Template")
                                .build());

        // 4. Tenant Manager for Tenant B1
        tmB1 =
                userRepository.save(
                        User.builder()
                                .app(appB)
                                .tenant(tenantB1)
                                .email("tm-b1-" + suffix + "@example.com")
                                .passwordHash("hashed")
                                .firstName("TM")
                                .lastName("B1")
                                .status(UserStatus.ACTIVE)
                                .build());
        Role tmRoleB =
                roleRepository
                        .findByTenantIdAndName(tenantB1.getId(), BuiltInRoles.TENANT_MANAGER)
                        .orElseThrow();
        userRoleRepository.save(new UserRole(tmB1, tmRoleB, tenantB1));

        // 5. Generate tokens
        IssuedAccessToken mgrB = accessTokenIssuer.issueForAppManager(managerB);
        managerBToken = mgrB.tokenValue();

        consoleClientB =
                clientRepository
                        .findByAppIdAndClientId(appB.getId(), "console_" + appB.getSlug())
                        .orElseThrow();
        IssuedAccessToken tmB =
                accessTokenIssuer.issueForUser(
                        tmB1, appB, tenantB1, consoleClientB, List.of(BuiltInRoles.TENANT_MANAGER));
        tmBToken = tmB.tokenValue();
    }

    @Test
    @DisplayName(
            "Verify authentication and actor coverage for all management endpoints under /api/v1/**")
    void testManagementEndpointCoverage() throws Exception {
        Map<RequestMappingInfo, HandlerMethod> handlerMethods = handlerMapping.getHandlerMethods();
        assertThat(handlerMethods).isNotEmpty();

        int checkedEndpointCount = 0;

        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMethods.entrySet()) {
            RequestMappingInfo mappingInfo = entry.getKey();
            HandlerMethod handlerMethod = entry.getValue();

            Set<String> patterns = mappingInfo.getPatternValues();
            Set<RequestMethod> methods = mappingInfo.getMethodsCondition().getMethods();

            for (String pattern : patterns) {
                if (!pattern.startsWith("/api/v1/")) {
                    continue;
                }
                if (EXCLUDED_PATTERNS.contains(pattern)) {
                    continue;
                }

                Set<RequestMethod> effectiveMethods =
                        methods.isEmpty() ? Set.of(RequestMethod.GET) : methods;

                for (RequestMethod method : effectiveMethods) {
                    checkedEndpointCount++;
                    runCoverageChecks(pattern, method, handlerMethod);
                }
            }
        }

        assertThat(checkedEndpointCount).isGreaterThanOrEqualTo(20);
    }

    @Test
    @DisplayName("Non-member App Manager cannot access role templates (403)")
    void nonMemberAppManagerCannotAccessRoleTemplates() throws Exception {
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/role-templates", appA.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerBToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Non-member App Manager cannot access audit events (403)")
    void nonMemberAppManagerCannotAccessAuditEvents() throws Exception {
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/audit-events", appA.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerBToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Tenant Manager cannot access role templates (403)")
    void tenantManagerCannotAccessRoleTemplates() throws Exception {
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/role-templates", appB.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tmBToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Tenant Manager cannot access tenants (403)")
    void tenantManagerCannotAccessTenants() throws Exception {
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/tenants", appB.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tmBToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Disabled former Tenant Manager cannot access permissions (403)")
    void disabledTenantManagerCannotAccessPermissions() throws Exception {
        tmB1.setStatus(UserStatus.DISABLED);
        userRepository.save(tmB1);

        mockMvc.perform(
                        get("/api/v1/apps/{appId}/permissions", appB.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tmBToken))
                .andExpect(status().isForbidden());

        // Restore active status
        tmB1.setStatus(UserStatus.ACTIVE);
        userRepository.save(tmB1);
    }

    @Test
    @DisplayName("Active Tenant Manager can access permissions (200)")
    void activeTenantManagerCanAccessPermissions() throws Exception {
        mockMvc.perform(
                        get("/api/v1/apps/{appId}/permissions", appB.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tmBToken))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Non-primary owner member App Manager cannot disable app (403)")
    void nonPrimaryOwnerCannotDisableApp() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppManager secondaryManager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("sec-mgr-" + suffix + "@example.com")
                                .passwordHash("hashed")
                                .firstName("Secondary")
                                .lastName("Manager")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        appMembershipRepository.save(
                AppMembership.builder()
                        .app(appA)
                        .appManager(secondaryManager)
                        .primaryOwner(false)
                        .status(AppMembershipStatus.ACTIVE)
                        .build());

        IssuedAccessToken secMgrToken = accessTokenIssuer.issueForAppManager(secondaryManager);

        mockMvc.perform(
                        post("/api/v1/apps/{appId}/disable", appA.getId())
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer " + secMgrToken.tokenValue()))
                .andExpect(status().isForbidden());
    }

    private void runCoverageChecks(
            String pattern, RequestMethod method, HandlerMethod handlerMethod) throws Exception {
        String resolvedUri = resolveUri(pattern);
        String requestBody = getSampleRequestBody(pattern, method);

        // Check 1: Unauthenticated request must return 401 Unauthorized
        MockHttpServletRequestBuilder unauthReq = buildRequest(method, resolvedUri, requestBody);
        mockMvc.perform(unauthReq).andExpect(status().isUnauthorized());

        // Check 2: Cross-app App Manager request
        // Endpoints with {appId} point to App A; Manager B has no access to App A and must receive
        // 403 Forbidden
        if (pattern.contains("{appId}")) {
            MockHttpServletRequestBuilder crossAppReq =
                    buildRequest(method, resolvedUri, requestBody)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + managerBToken);
            mockMvc.perform(crossAppReq).andExpect(status().isForbidden());
        }

        // Check 3: Tenant Manager request
        // Tenant Manager B has no access to App A or its tenants, and is not an App Manager.
        // Must receive 403 Forbidden
        MockHttpServletRequestBuilder tmReq =
                buildRequest(method, resolvedUri, requestBody)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tmBToken);
        mockMvc.perform(tmReq).andExpect(status().isForbidden());
    }

    private String resolveUri(String pattern) {
        return pattern.replace("{appId}", appA.getId().toString())
                .replace("{tenantId}", tenantA1.getId().toString())
                .replace("{userId}", userA1.getId().toString())
                .replace("{roleId}", roleA1.getId().toString())
                .replace("{clientId}", clientA.getClientId())
                .replace("{appManagerId}", managerA.getId().toString())
                .replace("{templateId}", templateA.getId().toString())
                .replace("{permissionId}", permissionA.getId().toString())
                .replace("{keyId}", UUID.randomUUID().toString())
                .replace("{providerId}", UUID.randomUUID().toString());
    }

    private MockHttpServletRequestBuilder buildRequest(
            RequestMethod method, String uri, String body) {
        MockHttpServletRequestBuilder builder;
        switch (method) {
            case GET -> builder = get(uri);
            case POST -> builder = post(uri);
            case PUT -> builder = put(uri);
            case PATCH -> builder = patch(uri);
            case DELETE -> builder = delete(uri);
            default -> builder = request(HttpMethod.valueOf(method.name()), uri);
        }

        if (body != null
                && (method == RequestMethod.POST
                        || method == RequestMethod.PUT
                        || method == RequestMethod.PATCH)) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }

        return builder;
    }

    private String getSampleRequestBody(String pattern, RequestMethod method) {
        if (method != RequestMethod.POST
                && method != RequestMethod.PUT
                && method != RequestMethod.PATCH) {
            return null;
        }

        if (pattern.endsWith("/identity-providers/discovery") && method == RequestMethod.POST) {
            return "{\"issuer\":\"https://idp.example.com\"}";
        }
        if (pattern.endsWith("/identity-providers") && method == RequestMethod.POST) {
            return "{\"alias\":\"cov-oidc\",\"displayName\":\"Coverage OIDC\",\"providerType\":\"OIDC\",\"issuer\":\"https://idp.example.com\",\"authorizationEndpoint\":\"https://idp.example.com/auth\",\"tokenEndpoint\":\"https://idp.example.com/token\",\"jwksUri\":\"https://idp.example.com/jwks\",\"clientId\":\"cov-client\",\"clientSecret\":\"cov-secret\",\"enabled\":false}";
        }
        if (pattern.contains("/identity-providers/") && method == RequestMethod.PATCH) {
            return "{\"displayName\":\"Coverage OIDC Updated\"}";
        }
        if (pattern.endsWith("/clients")) {
            return "{\"name\":\"Coverage Client\",\"clientType\":\"PUBLIC\"}";
        }
        if (pattern.contains("/clients/")) {
            return "{\"name\":\"Coverage Client Updated\"}";
        }
        if (pattern.endsWith("/managers")) {
            return "{\"email\":\"new-mgr@example.com\",\"firstName\":\"New\",\"lastName\":\"Manager\"}";
        }
        if (pattern.endsWith("/role-templates")) {
            return "{\"name\":\"COV_TEMPLATE\",\"description\":\"Coverage Template\"}";
        }
        if (pattern.contains("/role-templates/") && pattern.endsWith("/permissions")) {
            return "{\"permissionIds\":[]}";
        }
        if (pattern.contains("/role-templates/")) {
            return "{\"name\":\"COV_TEMPLATE_UPDATED\",\"description\":\"Coverage Template\"}";
        }
        if (pattern.endsWith("/permissions") && method == RequestMethod.POST) {
            return "{\"name\":\"cov:perm\",\"groupName\":\"test\",\"description\":\"Coverage Permission\"}";
        }
        if (pattern.contains("/permissions/")) {
            return "{\"description\":\"Updated Coverage Permission\"}";
        }
        if (pattern.endsWith("/tenants") && method == RequestMethod.POST) {
            return "{\"name\":\"Coverage Tenant\",\"slug\":\"cov-tenant\"}";
        }
        if (pattern.endsWith("/settings")) {
            return "{\"selfRegistration\":true}";
        }
        if (pattern.contains("/tenants/") && method == RequestMethod.PATCH) {
            return "{\"name\":\"Coverage Tenant Updated\"}";
        }
        if (pattern.endsWith("/roles") && method == RequestMethod.POST) {
            return "{\"name\":\"COV_ROLE\",\"description\":\"Coverage Role\"}";
        }
        if (pattern.contains("/roles/") && pattern.endsWith("/permissions")) {
            return "{\"permissionIds\":[]}";
        }
        if (pattern.contains("/roles/") && method == RequestMethod.PATCH) {
            return "{\"name\":\"COV_ROLE_UPDATED\",\"description\":\"Coverage Role\"}";
        }
        if (pattern.endsWith("/users") && method == RequestMethod.POST) {
            return "{\"email\":\"cov-user@example.com\"}";
        }
        if (pattern.contains("/users/") && method == RequestMethod.PATCH) {
            return "{\"firstName\":\"Cov\",\"lastName\":\"User\"}";
        }
        if (pattern.endsWith("/tenant-managers") && method == RequestMethod.POST) {
            return "{\"email\":\"cov-tm@example.com\"}";
        }
        if (pattern.endsWith("/apps") && method == RequestMethod.POST) {
            return "{\"name\":\"Coverage App\",\"slug\":\"cov-app\"}";
        }
        if (pattern.contains("/apps/{appId}") && method == RequestMethod.PATCH) {
            return "{\"name\":\"Coverage App Updated\"}";
        }

        return "{}";
    }
}
