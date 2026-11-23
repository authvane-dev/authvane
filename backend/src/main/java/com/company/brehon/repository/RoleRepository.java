package com.company.brehon.repository;

import com.company.brehon.model.Role;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface RoleRepository extends JpaRepository<Role, UUID> {

    Optional<Role> findByTenantIdAndName(UUID tenantId, String name);

    List<Role> findByTenantId(UUID tenantId);

    Page<Role> findByTenantId(UUID tenantId, Pageable pageable);

    List<Role> findByAppId(UUID appId);

    boolean existsByTenantIdAndName(UUID tenantId, String name);

    @Modifying
    @Query("DELETE FROM Role r WHERE r.tenant.id = :tenantId")
    void deleteByTenantId(@Param("tenantId") UUID tenantId);

    @Query(
            """
        SELECT r.id, p.name
        FROM Role r
        LEFT JOIN RolePermission rp ON rp.id.roleId = r.id AND rp.app.id = :appId
        LEFT JOIN rp.permission p ON p.status = PermissionStatus.ACTIVE
        WHERE r.app.id = :appId
          AND r.id IN :roleIds
    """)
    List<Object[]> resolveRolePermissions(
            @Param("appId") UUID appId, @Param("roleIds") Collection<UUID> roleIds);
}
