package com.company.uaa.schema;

import static org.junit.jupiter.api.Assertions.*;

import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.*;
import com.company.uaa.repository.*;
import com.company.uaa.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

@IntegrationTest
class TenantIsolationSchemaTest {

    @Autowired private AppRepository appRepository;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private RolePermissionRepository rolePermissionRepository;

    @Autowired private PermissionRepository permissionRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private jakarta.persistence.EntityManager entityManager;

    private App createApp() {
        return appRepository.save(
                App.builder()
                        .slug("app-" + UUID.randomUUID())
                        .name("Test App")
                        .status(AppStatus.ACTIVE)
                        .build());
    }

    private Tenant createTenant(App app) {
        return tenantRepository.save(
                Tenant.builder()
                        .app(app)
                        .slug("tenant-" + UUID.randomUUID())
                        .name("Test Tenant")
                        .status(TenantStatus.ACTIVE)
                        .build());
    }

    private Role createRole(App app, Tenant tenant, String name) {
        return roleRepository.save(Role.builder().app(app).tenant(tenant).name(name).build());
    }

    private User createUser(App app, Tenant tenant, String email) {
        return userRepository.save(
                User.builder()
                        .app(app)
                        .tenant(tenant)
                        .email(email)
                        .passwordHash("argon2id$dummyhash")
                        .status(UserStatus.ACTIVE)
                        .build());
    }

    private Permission createPermission(App app, String name) {
        return permissionRepository.save(
                Permission.builder()
                        .app(app)
                        .name(name)
                        .groupName("test")
                        .source(PermissionSource.MANUAL)
                        .status(PermissionStatus.ACTIVE)
                        .build());
    }

    @Test
    @DisplayName("Cannot assign Role from Tenant B to User from Tenant A")
    void cannotAssignRoleFromOtherTenantToUser() {
        App app = createApp();
        Tenant tenantA = createTenant(app);
        Tenant tenantB = createTenant(app);

        User userA = createUser(app, tenantA, "userA@example.com");
        Role roleB = createRole(app, tenantB, "ROLE_B");

        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    userRoleRepository.saveAndFlush(new UserRole(userA, roleB, tenantA));
                });
    }

    @Test
    @DisplayName("Cannot assign Permission from App B to Role from App A")
    void cannotAssignPermissionFromOtherAppToRole() {
        App appA = createApp();
        App appB = createApp();
        Tenant tenantA = createTenant(appA);

        Role roleA = createRole(appA, tenantA, "ROLE_A");
        Permission permB = createPermission(appB, "perm.b");

        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    rolePermissionRepository.saveAndFlush(new RolePermission(roleA, permB, appA));
                });
    }

    @Test
    @DisplayName("Tenant default role cannot belong to another tenant")
    void tenantDefaultRoleCannotBeFromAnotherTenant() {
        App app = createApp();
        Tenant tenantA = createTenant(app);
        Tenant tenantB = createTenant(app);

        Role roleB = createRole(app, tenantB, "ROLE_B");

        tenantA.setDefaultRole(roleB);
        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    tenantRepository.saveAndFlush(tenantA);
                });
    }

    @Test
    @DisplayName("When default role is deleted, tenant default_role_id becomes NULL")
    void whenDefaultRoleDeletedTenantDefaultRoleBecomesNull() {
        App app = createApp();
        Tenant tenant = createTenant(app);
        Role role = createRole(app, tenant, "DEFAULT_ROLE");

        tenant.setDefaultRole(role);
        tenant = tenantRepository.saveAndFlush(tenant);
        assertNotNull(tenant.getDefaultRole());

        roleRepository.delete(role);
        roleRepository.flush();

        Tenant reloaded = tenantRepository.findById(tenant.getId()).orElseThrow();
        assertNull(reloaded.getDefaultRole());
    }

    @Test
    @DisplayName("Cannot add duplicate email within same app; can across different apps")
    void emailUniquenessPerApp() {
        App app1 = createApp();
        App app2 = createApp();
        Tenant tenant1 = createTenant(app1);
        Tenant tenant2 = createTenant(app2);

        String email = "shared@example.com";
        createUser(app1, tenant1, email);

        // Same app duplicate -> FAILS
        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    createUser(app1, tenant1, email);
                });

        // Different app duplicate -> SUCCEEDS
        assertDoesNotThrow(
                () -> {
                    createUser(app2, tenant2, email);
                });
    }

    @Test
    @DisplayName("Cannot delete a permission that is assigned to a role (FK RESTRICT)")
    void cannotDeletePermissionAssignedToRole() {
        App app = createApp();
        Tenant tenant = createTenant(app);
        Role role = createRole(app, tenant, "MEMBER");
        Permission perm = createPermission(app, "read.items");

        rolePermissionRepository.saveAndFlush(new RolePermission(role, perm, app));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> {
                    permissionRepository.delete(perm);
                    permissionRepository.flush();
                });
    }

    @Test
    @DisplayName("When user is deleted, user_roles rows are cascaded")
    void whenUserDeletedUserRolesCascade() {
        App app = createApp();
        Tenant tenant = createTenant(app);
        Role role = createRole(app, tenant, "MEMBER");
        User user = createUser(app, tenant, "cascade@example.com");

        userRoleRepository.saveAndFlush(new UserRole(user, role, tenant));
        assertEquals(1, userRoleRepository.findRoleIdsByUserId(user.getId()).size());

        entityManager.clear();
        userRepository.deleteById(user.getId());
        userRepository.flush();

        assertEquals(0, userRoleRepository.findRoleIdsByUserId(user.getId()).size());
    }
}
