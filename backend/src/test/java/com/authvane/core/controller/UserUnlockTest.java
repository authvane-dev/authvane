package com.authvane.core.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.authvane.core.model.App;
import com.authvane.core.model.AppManager;
import com.authvane.core.model.AppManagerStatus;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.User;
import com.authvane.core.model.UserStatus;
import com.authvane.core.repository.AppManagerRepository;
import com.authvane.core.repository.AuditEventRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.service.AccessTokenIssuerService;
import com.authvane.core.service.AppProvisioningService;
import com.authvane.core.service.PasswordService;
import com.authvane.core.service.TenantProvisioningService;
import com.authvane.core.support.IntegrationTest;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class UserUnlockTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AppManagerRepository appManagerRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AuditEventRepository auditEventRepository;
    @Autowired private AppProvisioningService appProvisioningService;
    @Autowired private TenantProvisioningService tenantProvisioningService;
    @Autowired private AccessTokenIssuerService accessTokenIssuer;
    @Autowired private PasswordService passwordService;

    @Test
    @DisplayName(
            "Unlock endpoint clears lock, exposes lockedUntil in list/detail, and is idempotent when unlocked")
    void unlockUserAndLockedUntilVisibility() throws Exception {
        AppManager manager =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("unlock-mgr-" + UUID.randomUUID() + "@example.com")
                                .firstName("Unlock")
                                .lastName("Manager")
                                .passwordHash(passwordService.hash("ManagerPass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());

        String slug = "unlock-app-" + UUID.randomUUID().toString().substring(0, 8);
        App app = appProvisioningService.createApp(manager.getId(), "Unlock App", slug);
        Tenant tenant =
                tenantProvisioningService.createTenant(app.getId(), "default", "Default", false);

        Instant lockedUntil = Instant.now().plus(Duration.ofMinutes(15));
        User lockedUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("locked-" + UUID.randomUUID() + "@example.com")
                                .passwordHash(passwordService.hash("UserPass123!"))
                                .status(UserStatus.ACTIVE)
                                .lockedUntil(lockedUntil)
                                .lockoutCount(2)
                                .failedLoginCount(1)
                                .build());

        User expiredLockUser =
                userRepository.save(
                        User.builder()
                                .app(app)
                                .tenant(tenant)
                                .email("expired-" + UUID.randomUUID() + "@example.com")
                                .passwordHash(passwordService.hash("UserPass123!"))
                                .status(UserStatus.ACTIVE)
                                .lockedUntil(Instant.now().minus(Duration.ofMinutes(1)))
                                .lockoutCount(1)
                                .build());

        String token = accessTokenIssuer.issueForAppManager(manager).tokenValue();

        // Detail response shows lockedUntil for locked user and null for expired lock
        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}",
                                        app.getId(),
                                        tenant.getId(),
                                        lockedUser.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lockedUntil").isNotEmpty());

        mockMvc.perform(
                        get(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}",
                                        app.getId(),
                                        tenant.getId(),
                                        expiredLockUser.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lockedUntil").doesNotExist());

        // Unlock locked user -> 204 and ACCOUNT_UNLOCKED with reason=MANUAL
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/unlock",
                                        app.getId(),
                                        tenant.getId(),
                                        lockedUser.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());

        User afterUnlock = userRepository.findById(lockedUser.getId()).orElseThrow();
        assertNull(afterUnlock.getLockedUntil());
        assertEquals(0, afterUnlock.getLockoutCount());
        assertEquals(0, afterUnlock.getFailedLoginCount());

        long unlockEvents =
                auditEventRepository.findAll().stream()
                        .filter(
                                e ->
                                        AuditEventType.ACCOUNT_UNLOCKED
                                                        .name()
                                                        .equals(e.getEventType())
                                                && lockedUser.getId().equals(e.getTargetId())
                                                && "MANUAL".equals(e.getDetails().get("reason")))
                        .count();
        assertEquals(1L, unlockEvents);

        // Calling unlock again on already unlocked user returns 204 and records no extra event
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/unlock",
                                        app.getId(),
                                        tenant.getId(),
                                        lockedUser.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());

        long unlockEventsAfterSecond =
                auditEventRepository.findAll().stream()
                        .filter(
                                e ->
                                        AuditEventType.ACCOUNT_UNLOCKED
                                                        .name()
                                                        .equals(e.getEventType())
                                                && lockedUser.getId().equals(e.getTargetId()))
                        .count();
        assertEquals(1L, unlockEventsAfterSecond);

        // Unrelated manager gets 403
        AppManager outsider =
                appManagerRepository.save(
                        AppManager.builder()
                                .email("outsider-" + UUID.randomUUID() + "@example.com")
                                .firstName("Out")
                                .lastName("Sider")
                                .passwordHash(passwordService.hash("Pass123!"))
                                .status(AppManagerStatus.ACTIVE)
                                .build());
        String outsiderToken = accessTokenIssuer.issueForAppManager(outsider).tokenValue();
        mockMvc.perform(
                        post(
                                        "/api/v1/apps/{appId}/tenants/{tenantId}/users/{userId}/unlock",
                                        app.getId(),
                                        tenant.getId(),
                                        lockedUser.getId())
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());
    }
}
