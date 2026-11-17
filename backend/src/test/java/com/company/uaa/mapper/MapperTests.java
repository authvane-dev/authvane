package com.company.uaa.mapper;

import static org.junit.jupiter.api.Assertions.*;

import com.company.uaa.dto.app.AppResponse;
import com.company.uaa.dto.app.CreateAppRequest;
import com.company.uaa.dto.app.UpdateAppRequest;
import com.company.uaa.dto.appmanager.AppManagerResponse;
import com.company.uaa.dto.appmanager.CreateAppManagerRequest;
import com.company.uaa.dto.appmanager.InviteAppManagerRequest;
import com.company.uaa.dto.audit.AuditEventResponse;
import com.company.uaa.dto.audit.CreateAuditEventRequest;
import com.company.uaa.dto.permission.CreatePermissionRequest;
import com.company.uaa.dto.permission.PermissionResponse;
import com.company.uaa.dto.role.CreateRoleRequest;
import com.company.uaa.dto.role.RoleResponse;
import com.company.uaa.dto.tenant.CreateTenantRequest;
import com.company.uaa.dto.tenant.TenantResponse;
import com.company.uaa.dto.user.CreateUserRequest;
import com.company.uaa.dto.user.UserResponse;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.AppManager;
import com.company.uaa.model.entity.AuditEvent;
import com.company.uaa.model.entity.Permission;
import com.company.uaa.model.entity.RefreshToken;
import com.company.uaa.model.entity.Role;
import com.company.uaa.model.entity.Tenant;
import com.company.uaa.model.entity.User;
import com.company.uaa.model.entity.UserRole;
import com.company.uaa.model.entity.VerificationToken;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.AppStatus;
import com.company.uaa.model.enums.RevocationReason;
import com.company.uaa.model.enums.VerificationTokenType;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MapperTests {

    private AppMapper appMapper;
    private AppManagerMapper appManagerMapper;
    private AppMembershipMapper appMembershipMapper;
    private SigningKeyMapper signingKeyMapper;
    private ClientMapper clientMapper;
    private PermissionMapper permissionMapper;
    private RoleTemplateMapper roleTemplateMapper;
    private TenantMapper tenantMapper;
    private RoleMapper roleMapper;
    private UserMapper userMapper;
    private RefreshTokenMapper refreshTokenMapper;
    private VerificationTokenMapper verificationTokenMapper;
    private AuditEventMapper auditEventMapper;

    @BeforeEach
    void setUp() {
        permissionMapper = new PermissionMapper();
        roleMapper = new RoleMapper(permissionMapper);
        roleTemplateMapper = new RoleTemplateMapper(permissionMapper);
        userMapper = new UserMapper(roleMapper);
        appMapper = new AppMapper();
        appManagerMapper = new AppManagerMapper();
        appMembershipMapper = new AppMembershipMapper();
        signingKeyMapper = new SigningKeyMapper();
        clientMapper = new ClientMapper();
        tenantMapper = new TenantMapper();
        refreshTokenMapper = new RefreshTokenMapper();
        verificationTokenMapper = new VerificationTokenMapper();
        auditEventMapper = new AuditEventMapper();
    }

    @Test
    @DisplayName("AppMapper should map CreateAppRequest to App and App to AppResponse")
    void testAppMapper() {
        CreateAppRequest request =
                CreateAppRequest.builder()
                        .slug("acme-app")
                        .name("Acme Application")
                        .description("Acme app description")
                        .emailLinkBaseUrl("https://acme.com/auth")
                        .build();
        App entity = appMapper.toEntity(request);

        assertNotNull(entity);
        assertEquals("acme-app", entity.getSlug());
        assertEquals("Acme Application", entity.getName());
        assertEquals("Acme app description", entity.getDescription());
        assertEquals("https://acme.com/auth", entity.getEmailLinkBaseUrl());
        assertEquals(AppStatus.ACTIVE, entity.getStatus());

        entity.setId(UUID.randomUUID());
        AppResponse response = appMapper.toResponse(entity);
        assertNotNull(response);
        assertEquals(entity.getId(), response.getId());
        assertEquals("acme-app", response.getSlug());

        UpdateAppRequest updateRequest =
                UpdateAppRequest.builder()
                        .name("New Name")
                        .description("New Desc")
                        .status(AppStatus.DISABLED)
                        .build();
        appMapper.updateEntity(entity, updateRequest);
        assertEquals("New Name", entity.getName());
        assertEquals("New Desc", entity.getDescription());
        assertEquals(AppStatus.DISABLED, entity.getStatus());
    }

    @Test
    @DisplayName("AppManagerMapper should map create and invite requests")
    void testAppManagerMapper() {
        CreateAppManagerRequest createReq =
                CreateAppManagerRequest.builder()
                        .email("admin@acme.com")
                        .password("pass1234")
                        .firstName("John")
                        .lastName("Doe")
                        .build();
        AppManager manager = appManagerMapper.toEntity(createReq, "hashed_pw");

        assertNotNull(manager);
        assertEquals("admin@acme.com", manager.getEmail());
        assertEquals("hashed_pw", manager.getPasswordHash());
        assertEquals(AppManagerStatus.PENDING_VERIFICATION, manager.getStatus());

        InviteAppManagerRequest inviteReq =
                InviteAppManagerRequest.builder()
                        .appId(UUID.randomUUID())
                        .email("invited@acme.com")
                        .firstName("Jane")
                        .lastName("Smith")
                        .build();
        AppManager invited = appManagerMapper.toEntity(inviteReq);
        assertEquals("invited@acme.com", invited.getEmail());
        assertEquals(AppManagerStatus.INVITED, invited.getStatus());

        invited.setId(UUID.randomUUID());
        AppManagerResponse response = appManagerMapper.toResponse(invited);
        assertEquals(invited.getId(), response.getId());
        assertEquals("Jane", response.getFirstName());
    }

    @Test
    @DisplayName("PermissionMapper should convert endpoints and entities")
    void testPermissionMapper() {
        App app = new App();
        app.setId(UUID.randomUUID());

        List<com.company.uaa.model.core.EndpointDefinition> endpoints =
                List.of(
                        new com.company.uaa.model.core.EndpointDefinition(
                                "GET", "/api/v1/invoices"));
        CreatePermissionRequest req =
                CreatePermissionRequest.builder()
                        .appId(app.getId())
                        .name("invoice:read")
                        .groupName("Invoices")
                        .description("Read invoices")
                        .endpoints(endpoints)
                        .build();

        Permission permission = permissionMapper.toEntity(req, app);
        assertEquals("invoice:read", permission.getName());
        assertEquals(1, permission.getEndpoints().size());
        assertEquals("GET", permission.getEndpoints().get(0).getMethod());

        permission.setId(UUID.randomUUID());
        PermissionResponse res = permissionMapper.toResponse(permission);
        assertEquals(permission.getId(), res.getId());
        assertEquals(1, res.getEndpoints().size());
    }

    @Test
    @DisplayName("TenantMapper and RoleMapper should handle associations and responses")
    void testTenantAndRoleMapper() {
        App app = new App();
        app.setId(UUID.randomUUID());

        CreateTenantRequest tenantReq =
                CreateTenantRequest.builder()
                        .appId(app.getId())
                        .slug("tenant-alpha")
                        .name("Tenant Alpha")
                        .selfRegistrationEnabled(true)
                        .build();
        Tenant tenant = tenantMapper.toEntity(tenantReq, app);
        tenant.setId(UUID.randomUUID());

        Role defaultRole = new Role();
        defaultRole.setId(UUID.randomUUID());
        defaultRole.setName("USER");
        tenant.setDefaultRole(defaultRole);

        TenantResponse tenantRes = tenantMapper.toResponse(tenant);
        assertEquals("tenant-alpha", tenantRes.getSlug());
        assertEquals("USER", tenantRes.getDefaultRoleName());

        CreateRoleRequest roleReq =
                CreateRoleRequest.builder()
                        .appId(app.getId())
                        .tenantId(tenant.getId())
                        .name("EDITOR")
                        .description("Editor role")
                        .permissionIds(Set.of())
                        .build();
        Role role = roleMapper.toEntity(roleReq, app, tenant);
        role.setId(UUID.randomUUID());

        RoleResponse roleRes = roleMapper.toResponse(role);
        assertEquals("EDITOR", roleRes.getName());
        assertEquals(tenant.getId(), roleRes.getTenantId());
    }

    @Test
    @DisplayName("UserMapper should map user with roles")
    void testUserMapper() {
        App app = new App();
        app.setId(UUID.randomUUID());

        Tenant tenant = new Tenant();
        tenant.setId(UUID.randomUUID());

        CreateUserRequest req =
                CreateUserRequest.builder()
                        .appId(app.getId())
                        .tenantId(tenant.getId())
                        .email("user@tenant.com")
                        .password("secret")
                        .firstName("Alice")
                        .lastName("Wonderland")
                        .roleIds(Set.of())
                        .metadata(Map.of("department", "Engineering"))
                        .build();

        User user = userMapper.toEntity(req, app, tenant, "hashed_pw");
        user.setId(UUID.randomUUID());

        Role role = new Role();
        role.setId(UUID.randomUUID());
        role.setName("MEMBER");
        role.setApp(app);
        role.setTenant(tenant);

        UserRole userRole = new UserRole(user, role, tenant);
        user.setUserRoles(Set.of(userRole));

        UserResponse userRes = userMapper.toResponse(user);
        assertEquals(user.getId(), userRes.getId());
        assertEquals("user@tenant.com", userRes.getEmail());
        assertEquals(1, userRes.getRoles().size());
        assertEquals("MEMBER", userRes.getRoles().iterator().next().getName());
        assertEquals("Engineering", userRes.getMetadata().get("department"));
    }

    @Test
    @DisplayName("Token and Audit mappers should correctly map fields")
    void testTokenAndAuditMappers() {
        RefreshToken rt = new RefreshToken();
        rt.setId(UUID.randomUUID());
        rt.setFamilyId(UUID.randomUUID());
        rt.setRevokedReason(RevocationReason.LOGOUT);
        rt.setExpiresAt(Instant.now().plusSeconds(3600));

        var rtRes = refreshTokenMapper.toResponse(rt);
        assertEquals(rt.getId(), rtRes.getId());
        assertEquals(RevocationReason.LOGOUT, rtRes.getRevokedReason());

        VerificationToken vt = new VerificationToken();
        vt.setId(UUID.randomUUID());
        vt.setTokenType(VerificationTokenType.EMAIL_VERIFICATION);
        vt.setExpiresAt(Instant.now().plusSeconds(900));

        var vtRes = verificationTokenMapper.toResponse(vt);
        assertEquals(vt.getId(), vtRes.getId());
        assertEquals(VerificationTokenType.EMAIL_VERIFICATION, vtRes.getTokenType());

        CreateAuditEventRequest auditReq =
                CreateAuditEventRequest.builder()
                        .appId(UUID.randomUUID())
                        .tenantId(UUID.randomUUID())
                        .actor("SYSTEM")
                        .eventType("LOGIN_SUCCEEDED")
                        .targetType("USER")
                        .targetId(UUID.randomUUID())
                        .details(Map.of("ip", "127.0.0.1"))
                        .build();
        AuditEvent event = auditEventMapper.toEntity(auditReq);
        event.setId(UUID.randomUUID());

        AuditEventResponse auditRes = auditEventMapper.toResponse(event);
        assertEquals("LOGIN_SUCCEEDED", auditRes.getEventType());
        assertEquals("127.0.0.1", auditRes.getDetails().get("ip"));
    }
}
