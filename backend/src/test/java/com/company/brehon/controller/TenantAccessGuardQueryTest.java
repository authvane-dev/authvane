package com.company.brehon.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.company.brehon.config.security.AppUserPrincipal;
import com.company.brehon.model.*;
import com.company.brehon.repository.*;
import com.company.brehon.service.AppProvisioningService;
import com.company.brehon.service.TenantAccessGuardService;
import com.company.brehon.service.TenantProvisioningService;
import com.company.brehon.support.IntegrationTest;
import jakarta.persistence.EntityManagerFactory;
import java.util.Collections;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

@IntegrationTest
class TenantAccessGuardQueryTest {

    @Autowired private TenantAccessGuardService tenantAccessGuardService;

    @Autowired private AppManagerRepository appManagerRepository;

    @Autowired private AppProvisioningService appProvisioningService;

    @Autowired private TenantProvisioningService tenantProvisioningService;

    @Autowired private TenantRepository tenantRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private RoleRepository roleRepository;

    @Autowired private UserRoleRepository userRoleRepository;

    @Autowired private EntityManagerFactory entityManagerFactory;

    private App app;
    private Tenant tenant1;
    private Tenant tenant2;
    private User tenantManagerUser;
    private User regularUser;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        AppManager owner =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("owner-q-" + suffix + "@guard.com")
                                .passwordHash("$argon2id$v=19$fake")
                                .firstName("App")
                                .lastName("Owner")
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        app =
                appProvisioningService.createApp(
                        owner.getId(), "Guard App " + suffix, "guard-q-" + suffix);
        tenant1 =
                tenantProvisioningService.createTenant(
                        app.getId(), "t1-" + suffix, "Tenant 1", false);
        tenant2 =
                tenantProvisioningService.createTenant(
                        app.getId(), "t2-" + suffix, "Tenant 2", false);

        Role tmRole =
                roleRepository
                        .findByTenantIdAndName(tenant1.getId(), BuiltInRoles.TENANT_MANAGER)
                        .orElseThrow();

        tenantManagerUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant1)
                                .email("tm-" + suffix + "@example.com")
                                .passwordHash("hash")
                                .status(UserStatus.ACTIVE)
                                .build());
        userRoleRepository.save(new UserRole(tenantManagerUser, tmRole, tenant1));

        regularUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant1)
                                .email("reg-" + suffix + "@example.com")
                                .passwordHash("hash")
                                .status(UserStatus.ACTIVE)
                                .build());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticate(User user, String clientId) {
        AppUserPrincipal principal =
                new AppUserPrincipal(
                        user.getId(),
                        app.getId(),
                        user.getTenant().getId(),
                        clientId,
                        Collections.emptyList());
        Authentication auth =
                new UsernamePasswordAuthenticationToken(principal, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @Test
    @DisplayName("Active Tenant Manager call does not throw error")
    void testActiveTenantManagerSucceeds() {
        authenticate(tenantManagerUser, "console_" + app.getSlug());

        AppUserPrincipal result = tenantAccessGuardService.requireTenantManagerOfApp(app.getId());
        assertEquals(tenantManagerUser.getId(), result.userId());
    }

    @Test
    @DisplayName("User without TENANT_MANAGER role throws FORBIDDEN")
    void testUserWithoutRoleThrowsForbidden() {
        authenticate(regularUser, "console_" + app.getSlug());

        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () -> tenantAccessGuardService.requireTenantManagerOfApp(app.getId()));
        assertEquals(ErrorCode.FORBIDDEN, ex.getErrorCode());
        assertEquals("User does not have TENANT_MANAGER role", ex.getMessage());
    }

    @Test
    @DisplayName("Inactive user throws FORBIDDEN")
    void testInactiveUserThrowsForbidden() {
        tenantManagerUser.setStatus(UserStatus.DISABLED);
        userRepository.save(tenantManagerUser);

        authenticate(tenantManagerUser, "console_" + app.getSlug());

        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () -> tenantAccessGuardService.requireTenantManagerOfApp(app.getId()));
        assertEquals(ErrorCode.FORBIDDEN, ex.getErrorCode());
        assertEquals("User is not active", ex.getMessage());
    }

    @Test
    @DisplayName("Inactive tenant throws FORBIDDEN")
    void testInactiveTenantThrowsForbidden() {
        tenant1.setStatus(TenantStatus.INACTIVE);
        tenantRepository.save(tenant1);

        authenticate(tenantManagerUser, "console_" + app.getSlug());

        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () -> tenantAccessGuardService.requireTenantManagerOfApp(app.getId()));
        assertEquals(ErrorCode.FORBIDDEN, ex.getErrorCode());
        assertEquals("Tenant is not active", ex.getMessage());
    }

    @Test
    @DisplayName("Non-console client ID throws FORBIDDEN")
    void testNonConsoleClientThrowsForbidden() {
        authenticate(tenantManagerUser, "other_client");

        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () -> tenantAccessGuardService.requireTenantManagerOfApp(app.getId()));
        assertEquals(ErrorCode.FORBIDDEN, ex.getErrorCode());
        assertEquals("Access allowed only via console client", ex.getMessage());
    }

    @Test
    @DisplayName("Nonexistent appId in require(appId, tenantId) throws NOT_FOUND")
    void testNonexistentAppIdThrowsNotFound() {
        UUID nonExistent = UUID.randomUUID();
        AppUserPrincipal principal =
                new AppUserPrincipal(
                        tenantManagerUser.getId(),
                        nonExistent,
                        tenant1.getId(),
                        "console_" + app.getSlug(),
                        Collections.emptyList());
        Authentication auth =
                new UsernamePasswordAuthenticationToken(principal, null, Collections.emptyList());
        SecurityContextHolder.getContext().setAuthentication(auth);

        ApiException ex =
                assertThrows(
                        ApiException.class,
                        () -> tenantAccessGuardService.require(nonExistent, tenant1.getId()));
        assertEquals(ErrorCode.NOT_FOUND, ex.getErrorCode());
        assertEquals("Application not found: " + nonExistent, ex.getMessage());
    }

    @Test
    @DisplayName("Query count is exactly 1 statement execution for verifyTenantManager")
    void testQueryCountIsSingleStatement() {
        authenticate(tenantManagerUser, "console_" + app.getSlug());

        SessionFactory sessionFactory = entityManagerFactory.unwrap(SessionFactory.class);
        Statistics stats = sessionFactory.getStatistics();
        stats.setStatisticsEnabled(true);
        stats.clear();

        tenantAccessGuardService.requireTenantManagerOfApp(app.getId());

        assertEquals(1, stats.getPrepareStatementCount());
    }
}
