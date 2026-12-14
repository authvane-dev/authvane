package dev.authvane.core.service.impl;

import dev.authvane.core.controller.ApiException;
import dev.authvane.core.controller.ErrorCode;
import dev.authvane.core.dto.PermissionSyncItem;
import dev.authvane.core.dto.PermissionSyncRequest;
import dev.authvane.core.dto.PermissionSyncResponse;
import dev.authvane.core.model.App;
import dev.authvane.core.model.Client;
import dev.authvane.core.model.EndpointDefinition;
import dev.authvane.core.model.Permission;
import dev.authvane.core.model.PermissionSource;
import dev.authvane.core.model.PermissionStatus;
import dev.authvane.core.repository.AppRepository;
import dev.authvane.core.repository.ClientRepository;
import dev.authvane.core.repository.PermissionRepository;
import dev.authvane.core.service.PermissionSyncService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class PermissionSyncServiceImpl implements PermissionSyncService {

    private final PermissionRepository permissionRepository;
    private final AppRepository appRepository;
    private final ClientRepository clientRepository;

    @PersistenceContext private final EntityManager entityManager;

    @Transactional
    public PermissionSyncResponse syncPermissions(
            UUID appId, UUID clientId, PermissionSyncRequest request) {
        if (request == null || request.getPermissions() == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Permissions list cannot be null");
        }

        if (request.getPermissions().size() > 1000) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED, "Permissions list exceeds maximum limit of 1000");
        }

        // 1. Acquire transaction-scoped advisory lock per app
        acquireAdvisoryLock(appId);

        App app =
                appRepository
                        .findById(appId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                ErrorCode.NOT_FOUND, "Application not found"));

        Client client =
                clientRepository
                        .findById(clientId)
                        .orElseThrow(
                                () -> new ApiException(ErrorCode.NOT_FOUND, "Client not found"));

        List<PermissionSyncItem> items = request.getPermissions();

        // 2. Validate uniqueness within the incoming list
        Set<String> incomingNames = new LinkedHashSet<>();
        for (PermissionSyncItem item : items) {
            if (!incomingNames.add(item.getName())) {
                throw new ApiException(
                        ErrorCode.VALIDATION_FAILED,
                        "Duplicate permission name in request: " + item.getName());
            }
        }

        // 3. Find existing permissions and check for ownership conflicts
        List<Permission> existingWithName =
                incomingNames.isEmpty()
                        ? Collections.emptyList()
                        : permissionRepository.findByAppIdAndNameIn(appId, incomingNames);

        List<String> conflictingNames = new ArrayList<>();
        Map<String, Permission> existingMap = new HashMap<>();

        for (Permission p : existingWithName) {
            existingMap.put(p.getName(), p);

            if (p.getSource() == PermissionSource.MANUAL) {
                conflictingNames.add(p.getName());
            } else if (p.getSource() == PermissionSource.CODE) {
                if (p.getRegisteredByClient() == null
                        || !p.getRegisteredByClient().getId().equals(clientId)) {
                    conflictingNames.add(p.getName());
                }
            }
        }

        if (!conflictingNames.isEmpty()) {
            Map<String, Object> props = Map.of("conflictingPermissions", conflictingNames);
            throw new ApiException(
                    ErrorCode.PERMISSION_OWNED_BY_OTHER_CLIENT,
                    "Permissions already registered by another client or manually: "
                            + String.join(", ", conflictingNames),
                    props);
        }

        // 4. Upsert incoming permissions
        int createdCount = 0;
        int updatedCount = 0;

        for (PermissionSyncItem item : items) {
            Permission existing = existingMap.get(item.getName());
            List<EndpointDefinition> itemEndpoints =
                    item.getEndpoints() != null ? item.getEndpoints() : Collections.emptyList();

            if (existing == null) {
                Permission newPerm =
                        Permission.builder()
                                .app(app)
                                .name(item.getName())
                                .groupName(item.getGroup())
                                .description(item.getDescription())
                                .endpoints(new ArrayList<>(itemEndpoints))
                                .source(PermissionSource.CODE)
                                .registeredByClient(client)
                                .status(PermissionStatus.ACTIVE)
                                .build();
                permissionRepository.save(newPerm);
                createdCount++;
            } else {
                boolean changed = false;

                if (!Objects.equals(existing.getGroupName(), item.getGroup())) {
                    existing.setGroupName(item.getGroup());
                    changed = true;
                }
                if (!Objects.equals(existing.getDescription(), item.getDescription())) {
                    existing.setDescription(item.getDescription());
                    changed = true;
                }
                if (!Objects.equals(existing.getEndpoints(), itemEndpoints)) {
                    existing.setEndpoints(new ArrayList<>(itemEndpoints));
                    changed = true;
                }
                if (existing.getStatus() != PermissionStatus.ACTIVE) {
                    existing.setStatus(PermissionStatus.ACTIVE);
                    changed = true;
                }

                if (changed) {
                    permissionRepository.save(existing);
                    updatedCount++;
                }
            }
        }

        // 5. Mark missing CODE permissions previously registered by this client as DEPRECATED
        List<Permission> clientPermissions =
                permissionRepository.findByAppIdAndRegisteredByClientId(appId, clientId);
        int deprecatedCount = 0;

        for (Permission p : clientPermissions) {
            if (p.getSource() == PermissionSource.CODE
                    && p.getStatus() == PermissionStatus.ACTIVE) {
                if (!incomingNames.contains(p.getName())) {
                    p.setStatus(PermissionStatus.DEPRECATED);
                    permissionRepository.save(p);
                    deprecatedCount++;
                }
            }
        }

        log.info(
                "Synced permissions for app={}, client={}: created={}, updated={}, deprecated={}",
                appId,
                clientId,
                createdCount,
                updatedCount,
                deprecatedCount);

        return new PermissionSyncResponse(createdCount, updatedCount, deprecatedCount);
    }

    private void acquireAdvisoryLock(UUID appId) {
        long lockKey = appId.getMostSignificantBits();
        entityManager
                .createNativeQuery("SELECT pg_advisory_xact_lock(:lockKey)")
                .setParameter("lockKey", lockKey)
                .getSingleResult();
    }
}
