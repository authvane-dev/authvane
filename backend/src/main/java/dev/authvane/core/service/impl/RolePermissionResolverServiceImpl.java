package dev.authvane.core.service.impl;

import dev.authvane.core.controller.ApiException;
import dev.authvane.core.controller.ErrorCode;
import dev.authvane.core.dto.RolePermissionsResponse;
import dev.authvane.core.repository.RoleRepository;
import dev.authvane.core.service.RolePermissionResolverService;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RolePermissionResolverServiceImpl implements RolePermissionResolverService {

    private final RoleRepository roleRepository;

    @Transactional(readOnly = true)
    public RolePermissionsResponse resolve(UUID appId, Collection<UUID> roleIds) {
        if (roleIds == null || roleIds.isEmpty()) {
            return RolePermissionsResponse.of(Collections.emptyMap());
        }

        if (roleIds.size() > 100) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED, "Cannot query more than 100 role IDs at once");
        }

        List<Object[]> rows = roleRepository.resolveRolePermissions(appId, roleIds);

        Map<UUID, List<String>> result = new LinkedHashMap<>();
        for (Object[] row : rows) {
            UUID roleId = (UUID) row[0];
            String permName = (String) row[1];

            List<String> perms = result.computeIfAbsent(roleId, k -> new ArrayList<>());
            if (permName != null) {
                perms.add(permName);
            }
        }

        return RolePermissionsResponse.of(result);
    }
}
