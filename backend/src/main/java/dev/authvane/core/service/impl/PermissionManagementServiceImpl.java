package dev.authvane.core.service.impl;

import dev.authvane.core.controller.ApiException;
import dev.authvane.core.controller.ErrorCode;
import dev.authvane.core.dto.CreatePermissionRequest;
import dev.authvane.core.dto.PagedResponse;
import dev.authvane.core.dto.PermissionResponse;
import dev.authvane.core.dto.UpdatePermissionRequest;
import dev.authvane.core.mapper.PermissionMapper;
import dev.authvane.core.model.App;
import dev.authvane.core.model.AuditEventType;
import dev.authvane.core.model.AuditTargetType;
import dev.authvane.core.model.Permission;
import dev.authvane.core.model.PermissionSource;
import dev.authvane.core.model.PermissionStatus;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.repository.PermissionRepository;
import dev.authvane.core.repository.RolePermissionRepository;
import dev.authvane.core.repository.RoleTemplatePermissionRepository;
import dev.authvane.core.service.AppAccessGuardService;
import dev.authvane.core.service.AuditEventService;
import dev.authvane.core.service.PermissionManagementService;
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
