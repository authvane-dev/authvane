package com.company.brehon.service.impl;

import com.company.brehon.controller.ApiException;
import com.company.brehon.controller.ErrorCode;
import com.company.brehon.dto.CreatePermissionRequest;
import com.company.brehon.dto.PagedResponse;
import com.company.brehon.dto.PermissionResponse;
import com.company.brehon.dto.UpdatePermissionRequest;
import com.company.brehon.mapper.PermissionMapper;
import com.company.brehon.model.App;
import com.company.brehon.model.AuditEventType;
import com.company.brehon.model.AuditTargetType;
import com.company.brehon.model.Permission;
import com.company.brehon.model.PermissionSource;
import com.company.brehon.model.PermissionStatus;
import com.company.brehon.repository.AppRepository;
import com.company.brehon.repository.PermissionRepository;
import com.company.brehon.repository.RolePermissionRepository;
import com.company.brehon.repository.RoleTemplatePermissionRepository;
import com.company.brehon.service.AppAccessGuardService;
import com.company.brehon.service.AuditEventService;
import com.company.brehon.service.PermissionManagementService;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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
    public PagedResponse<PermissionResponse> listPermissions(
            UUID appId,
            UUID managerId,
            String group,
            PermissionStatus status,
            PermissionSource source,
            Pageable pageable) {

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

        Page<Permission> page = permissionRepository.findAll(spec, pageable);
        List<PermissionResponse> content =
                page.getContent().stream().map(permissionMapper::toResponse).toList();
        return PagedResponse.of(page, content);
    }

    @Transactional(readOnly = true)
    public PagedResponse<PermissionResponse> listActivePermissions(UUID appId, Pageable pageable) {
        Page<Permission> page =
                permissionRepository.findByAppIdAndStatus(appId, PermissionStatus.ACTIVE, pageable);
        List<PermissionResponse> content =
                page.getContent().stream().map(permissionMapper::toResponse).toList();
        return PagedResponse.of(page, content);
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
