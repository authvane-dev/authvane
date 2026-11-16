package com.company.uaa.repository;

import com.company.uaa.model.entity.RolePermission;
import com.company.uaa.model.entity.RolePermissionId;
import com.company.uaa.repository.projection.RolePermissionInfo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface RolePermissionRepository extends JpaRepository<RolePermission, RolePermissionId> {

    @Query("SELECT rp FROM RolePermission rp JOIN FETCH rp.permission WHERE rp.id.roleId = :roleId")
    List<RolePermission> findByIdRoleId(@Param("roleId") UUID roleId);

    void deleteByIdRoleId(UUID roleId);

    boolean existsByIdPermissionId(UUID permissionId);

    @Query("""
        SELECT new com.company.uaa.repository.projection.RolePermissionInfo(rp.id.roleId, p.name)
        FROM RolePermission rp
        JOIN rp.permission p
        WHERE rp.app.id = :appId
          AND rp.id.roleId IN :roleIds
          AND p.status = 'ACTIVE'
    """)
    List<RolePermissionInfo> findActivePermissionNamesByRoleIds(
            @Param("appId") UUID appId,
            @Param("roleIds") Collection<UUID> roleIds);
}
