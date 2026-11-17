package com.company.uaa.repository;

import com.company.uaa.model.entity.Role;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RoleRepository extends JpaRepository<Role, UUID> {

    Optional<Role> findByTenantIdAndName(UUID tenantId, String name);

    List<Role> findByTenantId(UUID tenantId);

    List<Role> findByAppId(UUID appId);

    boolean existsByTenantIdAndName(UUID tenantId, String name);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(
            "DELETE FROM Role r WHERE r.tenant.id = :tenantId")
    void deleteByTenantId(
            @org.springframework.data.repository.query.Param("tenantId") UUID tenantId);

    @org.springframework.data.jpa.repository.Query(
            """
        SELECT r.id, p.name
        FROM Role r
        LEFT JOIN RolePermission rp ON rp.id.roleId = r.id AND rp.app.id = :appId
        LEFT JOIN rp.permission p ON p.status = com.company.uaa.model.enums.PermissionStatus.ACTIVE
        WHERE r.app.id = :appId
          AND r.id IN :roleIds
    """)
    List<Object[]> resolveRolePermissions(
            @org.springframework.data.repository.query.Param("appId") UUID appId,
            @org.springframework.data.repository.query.Param("roleIds")
                    java.util.Collection<UUID> roleIds);
}
