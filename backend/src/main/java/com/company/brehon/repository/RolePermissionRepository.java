package com.company.brehon.repository;

import com.company.brehon.model.RolePermission;
import com.company.brehon.model.RolePermissionId;
import com.company.brehon.repository.projection.RolePermissionInfo;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface RolePermissionRepository extends JpaRepository<RolePermission, RolePermissionId> {

    @Query("SELECT rp FROM RolePermission rp JOIN FETCH rp.permission WHERE rp.id.roleId = :roleId")
    List<RolePermission> findByIdRoleId(@Param("roleId") UUID roleId);

    void deleteByIdRoleId(UUID roleId);

    @Modifying
    @Query(
            "DELETE FROM RolePermission rp WHERE rp.id.roleId = :roleId AND rp.id.permissionId = :permissionId")
    void deleteByIdRoleIdAndIdPermissionId(
            @Param("roleId") UUID roleId, @Param("permissionId") UUID permissionId);

    boolean existsByIdRoleIdAndIdPermissionId(UUID roleId, UUID permissionId);

    boolean existsByIdPermissionId(UUID permissionId);

    @Query(
            """
        SELECT rp.id.roleId, COUNT(rp.id.permissionId)
        FROM RolePermission rp
        WHERE rp.id.roleId IN :roleIds
        GROUP BY rp.id.roleId
    """)
    List<Object[]> countPermissionsByRoleIds(@Param("roleIds") Collection<UUID> roleIds);

    @Query(
            """
        SELECT new com.company.brehon.repository.projection.RolePermissionInfo(rp.id.roleId, p.name)
        FROM RolePermission rp
        JOIN rp.permission p
        WHERE rp.app.id = :appId
          AND rp.id.roleId IN :roleIds
          AND p.status = 'ACTIVE'
    """)
    List<RolePermissionInfo> findActivePermissionNamesByRoleIds(
            @Param("appId") UUID appId, @Param("roleIds") Collection<UUID> roleIds);
}
