package com.company.uaa.service.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.model.BuiltInRoles;
import com.company.uaa.model.entity.*;
import com.company.uaa.model.enums.AppManagerStatus;
import com.company.uaa.model.enums.PermissionSource;
import com.company.uaa.model.enums.PermissionStatus;
import com.company.uaa.model.enums.TenantStatus;
import com.company.uaa.repository.*;
import com.company.uaa.service.app.AppProvisioningService;
import com.company.uaa.support.IntegrationTest;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class TenantProvisioningTest {

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private RoleRepository roleRepository;

    @Autowired private RolePermissionRepository rolePermissionRepository;

    @Autowired private RoleTemplateRepository roleTemplateRepository;

    @Autowired private RoleTemplatePermissionRepository roleTemplatePermissionRepository;

    @Autowired private PermissionRepository permissionRepository;

    private App app1;
    private App app2;
    private AppManager owner;

    @BeforeEach
    void setUp() {
        owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("tenant-owner-" + UUID.randomUUID() + "@example.com")
                                .firstName("Tenant")
                                .lastName("Owner")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app1 =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Tenant App 1",
                        "ten-app1-" + UUID.randomUUID().toString().substring(0, 8));
        app2 =
                appProvisioningService.createApp(
                        owner.getId(),
                        "Tenant App 2",
                        "ten-app2-" + UUID.randomUUID().toString().substring(0, 8));
    }

    @Test
    @DisplayName(
            "11.1: New tenant has built-in TENANT_MANAGER and all template roles with active permissions")
    void testCreateTenantCopiesTemplatesAndBuiltInRole() {
        // Create active and deprecated permissions
        Permission activePerm1 =
                permissionRepository.save(
                        Permission.builder()
                                .app(app1)
                                .name("order:create")
                                .groupName("orders")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.ACTIVE)
                                .build());
        Permission activePerm2 =
                permissionRepository.save(
                        Permission.builder()
                                .app(app1)
                                .name("order:read")
                                .groupName("orders")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.ACTIVE)
                                .build());
        Permission deprecatedPerm =
                permissionRepository.save(
                        Permission.builder()
                                .app(app1)
                                .name("order:legacy")
                                .groupName("orders")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.DEPRECATED)
                                .build());

        // Create role template
        RoleTemplate template =
                roleTemplateRepository.save(
                        RoleTemplate.builder()
                                .app(app1)
                                .name("Order Specialist")
                                .description("Manages orders")
                                .build());

        // Assign permissions to template (including the deprecated one)
        roleTemplatePermissionRepository.save(
                new RoleTemplatePermission(template, activePerm1, app1));
        roleTemplatePermissionRepository.save(
                new RoleTemplatePermission(template, activePerm2, app1));
        roleTemplatePermissionRepository.save(
                new RoleTemplatePermission(template, deprecatedPerm, app1));

        // Create tenant
        Tenant tenant =
                tenantProvisioningService.createTenant(
                        app1.getId(), "acme-corp", "Acme Corporation", true);

        assertThat(tenant.getId()).isNotNull();
        assertThat(tenant.getStatus()).isEqualTo(TenantStatus.ACTIVE);
        assertThat(tenant.isSelfRegistrationEnabled()).isTrue();

        // Verify roles created for tenant
        List<Role> roles = roleRepository.findByTenantId(tenant.getId());
        assertThat(roles).hasSize(2); // TENANT_MANAGER + Order Specialist

        Role builtInRole = roles.stream().filter(Role::isBuiltIn).findFirst().orElseThrow();
        assertThat(builtInRole.getName()).isEqualTo(BuiltInRoles.TENANT_MANAGER);

        Role copiedRole = roles.stream().filter(r -> !r.isBuiltIn()).findFirst().orElseThrow();
        assertThat(copiedRole.getName()).isEqualTo("Order Specialist");
        assertThat(copiedRole.getDescription()).isEqualTo("Manages orders");

        // Verify permissions on copied role: active permissions copied, deprecated NOT copied
        List<RolePermission> rolePerms =
                rolePermissionRepository.findByIdRoleId(copiedRole.getId());
        assertThat(rolePerms).hasSize(2);
        List<String> assignedPermNames =
                rolePerms.stream().map(rp -> rp.getPermission().getName()).toList();
        assertThat(assignedPermNames).containsExactlyInAnyOrder("order:create", "order:read");
        assertThat(assignedPermNames).doesNotContain("order:legacy");
    }

    @Test
    @DisplayName("11.1: Template modifications after tenant creation do not affect tenant roles")
    void testTemplateModificationsDoNotAffectExistingTenant() {
        Permission p1 =
                permissionRepository.save(
                        Permission.builder()
                                .app(app1)
                                .name("item:read")
                                .groupName("items")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.ACTIVE)
                                .build());
        Permission p2 =
                permissionRepository.save(
                        Permission.builder()
                                .app(app1)
                                .name("item:write")
                                .groupName("items")
                                .source(PermissionSource.CODE)
                                .status(PermissionStatus.ACTIVE)
                                .build());

        RoleTemplate template =
                roleTemplateRepository.save(
                        RoleTemplate.builder()
                                .app(app1)
                                .name("Item Viewer")
                                .description("Can view items")
                                .build());
        roleTemplatePermissionRepository.save(new RoleTemplatePermission(template, p1, app1));

        Tenant tenant =
                tenantProvisioningService.createTenant(
                        app1.getId(), "beta-corp", "Beta Corp", true);

        // Now modify template by adding p2 and changing description
        template.setDescription("Updated template description");
        roleTemplateRepository.save(template);
        roleTemplatePermissionRepository.save(new RoleTemplatePermission(template, p2, app1));

        // Verify tenant's role has NOT changed
        Role tenantRole =
                roleRepository.findByTenantIdAndName(tenant.getId(), "Item Viewer").orElseThrow();
        assertThat(tenantRole.getDescription()).isEqualTo("Can view items");

        List<RolePermission> perms = rolePermissionRepository.findByIdRoleId(tenantRole.getId());
        assertThat(perms).hasSize(1);
        assertThat(perms.get(0).getPermission().getName()).isEqualTo("item:read");
    }

    @Test
    @DisplayName(
            "11.1: Same slug can be used in different apps, but rejected in same app (409 SLUG_TAKEN)")
    void testSlugUniquenessPerApp() {
        // Create in app 1
        Tenant t1 =
                tenantProvisioningService.createTenant(
                        app1.getId(), "shared-slug", "App 1 Tenant", true);
        assertThat(t1.getId()).isNotNull();

        // Same slug in app 2 should SUCCEED
        Tenant t2 =
                tenantProvisioningService.createTenant(
                        app2.getId(), "shared-slug", "App 2 Tenant", true);
        assertThat(t2.getId()).isNotNull();

        // Same slug again in app 1 should FAIL with SLUG_TAKEN
        assertThatThrownBy(
                        () ->
                                tenantProvisioningService.createTenant(
                                        app1.getId(), "shared-slug", "Duplicate Tenant", true))
                .isInstanceOf(ApiException.class)
                .satisfies(
                        ex ->
                                assertThat(((ApiException) ex).getErrorCode())
                                        .isEqualTo(ErrorCode.SLUG_TAKEN));
    }
}
