package com.company.brehon.service.impl;

import com.company.brehon.controller.ApiException;
import com.company.brehon.controller.ErrorCode;
import com.company.brehon.dto.RolePermissionsResponse;
import com.company.brehon.repository.RoleRepository;
import com.company.brehon.service.RolePermissionResolverService;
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
