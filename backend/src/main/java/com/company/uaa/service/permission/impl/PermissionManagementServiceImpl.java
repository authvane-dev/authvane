package com.company.uaa.service.permission.impl;

import com.company.uaa.controller.error.ApiException;
import com.company.uaa.controller.error.ErrorCode;
import com.company.uaa.dto.permission.CreatePermissionRequest;
import com.company.uaa.dto.permission.PermissionResponse;
import com.company.uaa.dto.permission.UpdatePermissionRequest;
import com.company.uaa.mapper.PermissionMapper;
import com.company.uaa.model.AuditTargetType;
import com.company.uaa.model.entity.App;
import com.company.uaa.model.entity.Permission;
import com.company.uaa.model.enums.AuditEventType;
import com.company.uaa.model.enums.PermissionSource;
import com.company.uaa.model.enums.PermissionStatus;
import com.company.uaa.repository.AppRepository;
import com.company.uaa.repository.PermissionRepository;
import com.company.uaa.repository.RolePermissionRepository;
import com.company.uaa.repository.RoleTemplatePermissionRepository;
import com.company.uaa.service.AuditEventService;
import com.company.uaa.service.access.AppAccessGuardService;
import com.company.uaa.service.permission.PermissionManagementService;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PermissionManagementServiceImpl implements PermissionManagementService {

    private final PermissionRepository permissionRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final RoleTemplatePermissionRepository roleTemplatePermissionRepository;
    private final AppRepository appRepository;
    private final AppAccessGuardService appAccessGuard;
    private final PermissionMapper permissionMapper;
    private final AuditEventService auditEventService;

    @Transactional(readOnly = true)
    public List<PermissionResponse> listPermissions(
            UUID appId,
            UUID managerId,
            String group,
            PermissionStatus status,
            PermissionSource source) {

        appAccessGuard.requireMember(appId, managerId);

        Specification<Permission> spec =
                (root, query, cb) -> {
                    List<Predicate> predicates = new ArrayList<>();
                    predicates.add(cb.equal(root.get("app").get("id"), appId));

                    if (group != null && !group.isBlank()) {
                        predicates.add(cb.equal(root.get("groupName"), group.trim()));
                    }
                    if (status != null) {
                        predicates.add(cb.equal(root.get("status"), status));
                    }
                    if (source != null) {
                        predicates.add(cb.equal(root.get("source"), source));
                    }

                    return cb.and(predicates.toArray(new Predicate[0]));
                };

        return permissionRepository
                .findAll(spec, Sort.by("groupName").ascending().and(Sort.by("name").ascending()))
                .stream()
                .map(permissionMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PermissionResponse> listActivePermissions(UUID appId) {
        return permissionRepository.findByAppIdAndStatus(appId, PermissionStatus.ACTIVE).stream()
                .sorted(
                        (a, b) -> {
                            String gA = a.getGroupName() != null ? a.getGroupName() : "";
                            String gB = b.getGroupName() != null ? b.getGroupName() : "";
                            int c = gA.compareToIgnoreCase(gB);
                            if (c != 0) return c;
                            return a.getName().compareToIgnoreCase(b.getName());
                        })
                .map(permissionMapper::toResponse)
                .toList();
    }

    @Transactional
    public PermissionResponse createPermission(
            UUID appId, UUID managerId, CreatePermissionRequest request) {
        appAccessGuard.requireMember(appId, managerId);

        String trimmedName = request.getName().trim();
        if (permissionRepository.existsByAppIdAndName(appId, trimmedName)) {
            throw new ApiException(
                    ErrorCode.CONFLICT, "Permission name already exists: " + trimmedName);
        }

        App app =
                appRepository
                        .findById(appId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND, "Application not found"));

        Permission permission =
                Permission.builder()
                        .app(app)
                        .name(trimmedName)
                        .groupName(request.getGroupName().trim())
                        .description(
                                request.getDescription() != null
                                        ? request.getDescription().trim()
                                        : null)
                        .endpoints(
                                request.getEndpoints() != null
                                        ? new ArrayList<>(request.getEndpoints())
                                        : new ArrayList<>())
                        .source(PermissionSource.MANUAL)
                        .status(PermissionStatus.ACTIVE)
                        .build();

        Permission saved = permissionRepository.save(permission);

        auditEventService.record(
                appId,
                null,
                AuditEventType.PERMISSION_CREATED,
                AuditTargetType.PERMISSION,
                saved.getId(),
                Map.of("name", saved.getName(), "group", saved.getGroupName()));

        log.info(
                "Created manual permission id={}, name={} for app={}",
                saved.getId(),
                saved.getName(),
                appId);
        return permissionMapper.toResponse(saved);
    }

    @Transactional
    public PermissionResponse updatePermission(
            UUID appId, UUID managerId, UUID permissionId, UpdatePermissionRequest request) {
        appAccessGuard.requireMember(appId, managerId);

        Permission permission =
                permissionRepository
                        .findById(permissionId)
                        .filter(p -> p.getApp().getId().equals(appId))
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND, "Permission not found"));

        if (permission.getSource() == PermissionSource.CODE) {
            throw new ApiException(
                    ErrorCode.PERMISSION_READ_ONLY,
                    "Code-defined permissions are read-only and cannot be updated manually");
        }

        if (request.getGroupName() != null && !request.getGroupName().isBlank()) {
            permission.setGroupName(request.getGroupName().trim());
        }
        if (request.getDescription() != null) {
            permission.setDescription(request.getDescription().trim());
        }

        Permission updated = permissionRepository.save(permission);

        auditEventService.record(
                appId,
                null,
                AuditEventType.PERMISSION_UPDATED,
                AuditTargetType.PERMISSION,
                updated.getId(),
                Map.of("name", updated.getName(), "group", updated.getGroupName()));

        log.info(
                "Updated manual permission id={}, name={} for app={}",
                updated.getId(),
                updated.getName(),
                appId);
        return permissionMapper.toResponse(updated);
    }

    @Transactional
    public void deletePermission(UUID appId, UUID managerId, UUID permissionId) {
        appAccessGuard.requireMember(appId, managerId);

        Permission permission =
                permissionRepository
                        .findById(permissionId)
                        .filter(p -> p.getApp().getId().equals(appId))
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND, "Permission not found"));

        if (permission.getSource() == PermissionSource.CODE) {
            throw new ApiException(
                    ErrorCode.PERMISSION_READ_ONLY,
                    "Code-defined permissions are read-only and cannot be deleted manually");
        }

        if (rolePermissionRepository.existsByIdPermissionId(permissionId)
                || roleTemplatePermissionRepository.existsByIdPermissionId(permissionId)) {
            throw new ApiException(
                    ErrorCode.PERMISSION_IN_USE,
                    "Permission is assigned to one or more roles or templates");
        }

        permissionRepository.delete(permission);

        auditEventService.record(
                appId,
                null,
                AuditEventType.PERMISSION_DELETED,
                AuditTargetType.PERMISSION,
                permissionId,
                Map.of("name", permission.getName()));

        log.info(
                "Deleted manual permission id={}, name={} for app={}",
                permissionId,
                permission.getName(),
                appId);
    }
}
