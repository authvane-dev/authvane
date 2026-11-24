package com.authvane.core.service.impl;

import com.authvane.core.controller.ApiException;
import com.authvane.core.controller.ErrorCode;
import com.authvane.core.dto.CreateTenantRequest;
import com.authvane.core.dto.PagedResponse;
import com.authvane.core.dto.RoleResponse;
import com.authvane.core.dto.TenantResponse;
import com.authvane.core.dto.TenantSummaryResponse;
import com.authvane.core.dto.UpdateTenantRequest;
import com.authvane.core.dto.UpdateTenantSettingsRequest;
import com.authvane.core.model.AuditEventType;
import com.authvane.core.model.AuditTargetType;
import com.authvane.core.model.BuiltInRoles;
import com.authvane.core.model.RevocationReason;
import com.authvane.core.model.Role;
import com.authvane.core.model.Tenant;
import com.authvane.core.model.TenantStatus;
import com.authvane.core.repository.RefreshTokenRepository;
import com.authvane.core.repository.RoleRepository;
import com.authvane.core.repository.TenantRepository;
import com.authvane.core.repository.UserRepository;
import com.authvane.core.service.AppAccessGuardService;
import com.authvane.core.service.AuditEventService;
import com.authvane.core.service.TenantManagementService;
import com.authvane.core.service.TenantProvisioningService;
import java.time.Clock;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class TenantManagementServiceImpl implements TenantManagementService {

    private final TenantRepository tenantRepository;
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final TenantProvisioningService tenantProvisioningService;
    private final AppAccessGuardService appAccessGuard;
    private final AuditEventService auditEventService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PagedResponse<TenantSummaryResponse> listTenants(
            UUID appId, UUID managerId, String query, Pageable pageable) {
        appAccessGuard.requireMember(appId, managerId);

        Page<Tenant> page =
                (query == null || query.isBlank())
                        ? tenantRepository.findByAppId(appId, pageable)
                        : tenantRepository.searchByAppId(appId, likePattern(query), pageable);
        if (page.isEmpty()) {
            return PagedResponse.<TenantSummaryResponse>builder()
                    .content(Collections.emptyList())
                    .page(page.getNumber())
                    .size(page.getSize())
                    .totalElements(page.getTotalElements())
                    .totalPages(page.getTotalPages())
                    .first(page.isFirst())
                    .last(page.isLast())
                    .build();
        }

        List<UUID> tenantIds = page.getContent().stream().map(Tenant::getId).toList();
        List<Object[]> userCounts = userRepository.countUsersByTenantIds(tenantIds);
        Map<UUID, Long> countMap =
                userCounts.stream()
                        .collect(Collectors.toMap(row -> (UUID) row[0], row -> (Long) row[1]));

        List<TenantSummaryResponse> content =
                page.getContent().stream()
                        .map(
                                t ->
                                        TenantSummaryResponse.builder()
                                                .id(t.getId())
                                                .appId(appId)
                                                .slug(t.getSlug())
                                                .name(t.getName())
                                                .status(t.getStatus())
                                                .selfRegistrationEnabled(
                                                        t.isSelfRegistrationEnabled())
                                                .userCount(countMap.getOrDefault(t.getId(), 0L))
                                                .createdAt(t.getCreatedAt())
                                                .build())
                        .toList();

        return PagedResponse.<TenantSummaryResponse>builder()
                .content(content)
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .first(page.isFirst())
                .last(page.isLast())
                .build();
    }

    @Transactional(readOnly = true)
    public TenantResponse getTenant(UUID appId, UUID managerId, UUID tenantId) {
        appAccessGuard.requireMember(appId, managerId);
        return getTenant(appId, tenantId);
    }

    @Transactional(readOnly = true)
    public TenantResponse getTenant(UUID appId, UUID tenantId) {
        Tenant tenant = findTenant(appId, tenantId);
        long userCount = userRepository.countByTenantId(tenantId);

        return toTenantResponse(tenant, userCount);
    }

    @Transactional
    public TenantResponse createTenant(UUID appId, UUID managerId, CreateTenantRequest request) {
        appAccessGuard.requireMember(appId, managerId);

        Tenant tenant =
                tenantProvisioningService.createTenant(
                        appId,
                        request.getSlug(),
                        request.getName(),
                        request.getSelfRegistrationEnabled());

        return toTenantResponse(tenant, 0L);
    }

    @Transactional
    public TenantResponse updateTenant(
            UUID appId, UUID managerId, UUID tenantId, UpdateTenantRequest request) {
        appAccessGuard.requireMember(appId, managerId);

        Tenant tenant = findTenant(appId, tenantId);

        if (request.getName() != null && !request.getName().isBlank()) {
            tenant.setName(request.getName().trim());
        }

        if (request.getSelfRegistrationEnabled() != null) {
            tenant.setSelfRegistrationEnabled(request.getSelfRegistrationEnabled());
        }

        if (request.getDefaultRoleId() != null) {
            Role role =
                    roleRepository
                            .findById(request.getDefaultRoleId())
                            .orElseThrow(
                                    () ->
                                            new ApiException(
                                                    ErrorCode.INVALID_DEFAULT_ROLE,
                                                    "Role not found"));

            if (!role.getApp().getId().equals(appId)
                    || !role.getTenant().getId().equals(tenantId)) {
                throw new ApiException(
                        ErrorCode.INVALID_DEFAULT_ROLE, "Role does not belong to this tenant");
            }

            if (role.isBuiltIn() || BuiltInRoles.TENANT_MANAGER.equalsIgnoreCase(role.getName())) {
                throw new ApiException(
                        ErrorCode.INVALID_DEFAULT_ROLE,
                        "TENANT_MANAGER role cannot be set as default role");
            }

            tenant.setDefaultRole(role);
        }

        Tenant saved = tenantRepository.save(tenant);
        long userCount = userRepository.countByTenantId(tenantId);

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.TENANT_UPDATED,
                AuditTargetType.TENANT,
                tenantId,
                Map.of(
                        "name",
                        saved.getName(),
                        "selfRegistrationEnabled",
                        saved.isSelfRegistrationEnabled()));

        return toTenantResponse(saved, userCount);
    }

    @Transactional
    public TenantResponse updateTenantSettings(
            UUID appId, UUID tenantId, UpdateTenantSettingsRequest request) {
        Tenant tenant = findTenant(appId, tenantId);

        if (request.getSelfRegistrationEnabled() != null) {
            tenant.setSelfRegistrationEnabled(request.getSelfRegistrationEnabled());
        }

        if (request.getDefaultRoleId() != null) {
            Role role =
                    roleRepository
                            .findById(request.getDefaultRoleId())
                            .orElseThrow(
                                    () ->
                                            new ApiException(
                                                    ErrorCode.INVALID_DEFAULT_ROLE,
                                                    "Role not found"));

            if (!role.getApp().getId().equals(appId)
                    || !role.getTenant().getId().equals(tenantId)) {
                throw new ApiException(
                        ErrorCode.INVALID_DEFAULT_ROLE, "Role does not belong to this tenant");
            }

            if (role.isBuiltIn() || BuiltInRoles.TENANT_MANAGER.equalsIgnoreCase(role.getName())) {
                throw new ApiException(
                        ErrorCode.INVALID_DEFAULT_ROLE,
                        "TENANT_MANAGER role cannot be set as default role");
            }

            tenant.setDefaultRole(role);
        }

        Tenant saved = tenantRepository.save(tenant);
        long userCount = userRepository.countByTenantId(tenantId);

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.TENANT_UPDATED,
                AuditTargetType.TENANT,
                tenantId,
                Map.of(
                        "selfRegistrationEnabled",
                        saved.isSelfRegistrationEnabled(),
                        "defaultRoleId",
                        saved.getDefaultRole() != null
                                ? saved.getDefaultRole().getId().toString()
                                : "none"));

        return toTenantResponse(saved, userCount);
    }

    @Transactional
    public void disableTenant(UUID appId, UUID managerId, UUID tenantId) {
        appAccessGuard.requireMember(appId, managerId);

        Tenant tenant = findTenant(appId, tenantId);
        tenant.setStatus(TenantStatus.INACTIVE);
        tenantRepository.save(tenant);

        refreshTokenRepository.revokeByTenantId(
                tenantId, RevocationReason.TENANT_DISABLED, clock.instant());

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.TENANT_DISABLED,
                AuditTargetType.TENANT,
                tenantId,
                Map.of("status", TenantStatus.INACTIVE.name()));

        log.info("Disabled tenant id={} for app={}", tenantId, appId);
    }

    @Transactional
    public void enableTenant(UUID appId, UUID managerId, UUID tenantId) {
        appAccessGuard.requireMember(appId, managerId);

        Tenant tenant = findTenant(appId, tenantId);
        tenant.setStatus(TenantStatus.ACTIVE);
        tenantRepository.save(tenant);

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.TENANT_ENABLED,
                AuditTargetType.TENANT,
                tenantId,
                Map.of("status", TenantStatus.ACTIVE.name()));

        log.info("Enabled tenant id={} for app={}", tenantId, appId);
    }

    @Transactional
    public void deleteTenant(UUID appId, UUID managerId, UUID tenantId) {
        appAccessGuard.requireMember(appId, managerId);

        Tenant tenant = findTenant(appId, tenantId);

        if (tenant.getStatus() != TenantStatus.INACTIVE) {
            throw new ApiException(
                    ErrorCode.TENANT_MUST_BE_INACTIVE,
                    "Tenant must be in INACTIVE status before it can be deleted");
        }

        // 1. Clear default_role_id to break circular foreign key constraint
        tenant.setDefaultRole(null);
        tenantRepository.saveAndFlush(tenant);

        // 2. Delete users (cascades to user_roles, refresh_tokens, verification_tokens)
        userRepository.deleteByTenantId(tenantId);

        // 3. Delete roles (cascades to role_permissions)
        roleRepository.deleteByTenantId(tenantId);

        // 4. Delete tenant
        tenantRepository.delete(tenant);

        auditEventService.record(
                appId,
                tenantId,
                AuditEventType.TENANT_DELETED,
                AuditTargetType.TENANT,
                tenantId,
                Map.of("slug", tenant.getSlug(), "name", tenant.getName()));

        log.info("Deleted tenant id={}, slug={} for app={}", tenantId, tenant.getSlug(), appId);
    }

    @Transactional(readOnly = true)
    public List<RoleResponse> listRoles(UUID appId, UUID managerId, UUID tenantId) {
        appAccessGuard.requireMember(appId, managerId);
        findTenant(appId, tenantId);

        List<Role> roles = roleRepository.findByTenantId(tenantId);
        return roles.stream()
                .map(
                        r ->
                                RoleResponse.builder()
                                        .id(r.getId())
                                        .appId(appId)
                                        .tenantId(tenantId)
                                        .name(r.getName())
                                        .description(r.getDescription())
                                        .builtIn(r.isBuiltIn())
                                        .createdAt(r.getCreatedAt())
                                        .updatedAt(r.getUpdatedAt())
                                        .build())
                .toList();
    }

    private Tenant findTenant(UUID appId, UUID tenantId) {
        return tenantRepository
                .findById(tenantId)
                .filter(t -> t.getApp().getId().equals(appId))
                .orElseThrow(
                        () ->
                                new ApiException(
                                        ErrorCode.NOT_FOUND, "Tenant not found: " + tenantId));
    }

    private TenantResponse toTenantResponse(Tenant tenant, long userCount) {
        return TenantResponse.builder()
                .id(tenant.getId())
                .appId(tenant.getApp().getId())
                .slug(tenant.getSlug())
                .name(tenant.getName())
                .status(tenant.getStatus())
                .selfRegistrationEnabled(tenant.isSelfRegistrationEnabled())
                .defaultRoleId(
                        tenant.getDefaultRole() != null ? tenant.getDefaultRole().getId() : null)
                .defaultRoleName(
                        tenant.getDefaultRole() != null ? tenant.getDefaultRole().getName() : null)
                .userCount(userCount)
                .createdAt(tenant.getCreatedAt())
                .updatedAt(tenant.getUpdatedAt())
                .createdBy(tenant.getCreatedBy())
                .updatedBy(tenant.getUpdatedBy())
                .build();
    }

    private static String likePattern(String query) {
        String escaped =
                query.trim()
                        .toLowerCase(java.util.Locale.ROOT)
                        .replace("\\", "\\\\")
                        .replace("%", "\\%")
                        .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
