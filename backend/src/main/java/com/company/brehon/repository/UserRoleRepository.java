package com.company.brehon.repository;

import com.company.brehon.model.UserRole;
import com.company.brehon.model.UserRoleId;
import com.company.brehon.repository.projection.UserRoleAssignmentInfo;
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
public interface UserRoleRepository extends JpaRepository<UserRole, UserRoleId> {

    @Query(
            """
        SELECT new com.company.brehon.repository.projection.UserRoleAssignmentInfo(ur.id.userId, ur.id.roleId, r.name, r.description)
        FROM UserRole ur
        JOIN ur.role r
        WHERE ur.id.userId IN :userIds
    """)
    List<UserRoleAssignmentInfo> findRolesByUserIds(@Param("userIds") Collection<UUID> userIds);

    @Query("SELECT ur.id.roleId FROM UserRole ur WHERE ur.id.userId = :userId")
    List<UUID> findRoleIdsByUserId(@Param("userId") UUID userId);

    @Query("SELECT r.name FROM UserRole ur JOIN ur.role r WHERE ur.id.userId = :userId")
    List<String> findRoleNamesByUserId(@Param("userId") UUID userId);

    List<UserRole> findByIdUserId(UUID userId);

    @Query(
            """
        SELECT ur FROM UserRole ur
        JOIN FETCH ur.user u
        JOIN ur.role r
        WHERE ur.tenant.id = :tenantId AND r.name = :roleName
    """)
    List<UserRole> findByTenantIdAndRoleName(
            @Param("tenantId") UUID tenantId, @Param("roleName") String roleName);

    @Query(
            value =
                    """
        SELECT ur FROM UserRole ur
        JOIN FETCH ur.user u
        JOIN ur.role r
        WHERE ur.tenant.id = :tenantId AND r.name = :roleName
    """,
            countQuery =
                    """
        SELECT COUNT(ur) FROM UserRole ur
        JOIN ur.role r
        WHERE ur.tenant.id = :tenantId AND r.name = :roleName
    """)
    Page<UserRole> findByTenantIdAndRoleName(
            @Param("tenantId") UUID tenantId,
            @Param("roleName") String roleName,
            Pageable pageable);

    @Query(
            """
        SELECT ur FROM UserRole ur
        JOIN ur.role r
        WHERE ur.user.id = :userId AND ur.tenant.id = :tenantId AND r.name = :roleName
    """)
    Optional<UserRole> findByUserIdAndTenantIdAndRoleName(
            @Param("userId") UUID userId,
            @Param("tenantId") UUID tenantId,
            @Param("roleName") String roleName);

    boolean existsByIdUserIdAndIdRoleId(UUID userId, UUID roleId);

    @Query(
            """
        SELECT ur.id.roleId, COUNT(ur.id.userId)
        FROM UserRole ur
        WHERE ur.id.roleId IN :roleIds
        GROUP BY ur.id.roleId
    """)
    List<Object[]> countUsersByRoleIds(@Param("roleIds") Collection<UUID> roleIds);

    @Modifying
    @Query("DELETE FROM UserRole ur WHERE ur.id.userId = :userId AND ur.id.roleId = :roleId")
    void deleteByIdUserIdAndIdRoleId(@Param("userId") UUID userId, @Param("roleId") UUID roleId);

    @Modifying
    @Query("DELETE FROM UserRole ur WHERE ur.id.roleId = :roleId")
    void deleteByIdRoleId(@Param("roleId") UUID roleId);

    void deleteByIdUserId(UUID userId);
}
