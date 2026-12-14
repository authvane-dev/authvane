package dev.authvane.core.repository;

import dev.authvane.core.model.User;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

    @Query("SELECT u FROM User u JOIN FETCH u.app JOIN FETCH u.tenant WHERE u.id = :id")
    Optional<User> findByIdWithAppAndTenant(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);

    Optional<User> findByAppIdAndEmail(UUID appId, String email);

    Optional<User> findByTenantIdAndEmail(UUID tenantId, String email);

    List<User> findByTenantId(UUID tenantId);

    List<User> findByAppId(UUID appId);

    boolean existsByAppIdAndEmail(UUID appId, String email);

    boolean existsByTenantIdAndEmail(UUID tenantId, String email);

    long countByTenantId(UUID tenantId);

    Page<User> findByTenantId(UUID tenantId, Pageable pageable);

    @Query(
            """
        SELECT u FROM User u
        WHERE u.tenant.id = :tenantId
          AND (LOWER(u.email) LIKE :pattern ESCAPE '\\'
               OR LOWER(u.firstName) LIKE :pattern ESCAPE '\\'
               OR LOWER(u.lastName) LIKE :pattern ESCAPE '\\')
    """)
    Page<User> searchByTenantId(
            @Param("tenantId") UUID tenantId, @Param("pattern") String pattern, Pageable pageable);

    @Query(
            """
        SELECT u.tenant.id, COUNT(u)
        FROM User u
        WHERE u.tenant.id IN :tenantIds
        GROUP BY u.tenant.id
    """)
    List<Object[]> countUsersByTenantIds(@Param("tenantIds") Collection<UUID> tenantIds);

    @Modifying
    @Query("DELETE FROM User u WHERE u.tenant.id = :tenantId")
    void deleteByTenantId(@Param("tenantId") UUID tenantId);

    @Query(
            """
        SELECT new dev.authvane.core.repository.projection.TenantManagerAccessInfo(
            a.slug, u.id, u.status, t.id, t.status, ta.id,
            (SELECT COUNT(ur) FROM UserRole ur JOIN ur.role r
                WHERE ur.id.userId = :userId AND r.name = :roleName))
        FROM App a
        LEFT JOIN Tenant t ON t.id = :tenantId
        LEFT JOIN t.app ta
        LEFT JOIN User u ON u.id = :userId
        WHERE a.id = :appId
    """)
    Optional<dev.authvane.core.repository.projection.TenantManagerAccessInfo>
            findTenantManagerAccessInfo(
                    @Param("appId") UUID appId,
                    @Param("tenantId") UUID tenantId,
                    @Param("userId") UUID userId,
                    @Param("roleName") String roleName);
}
