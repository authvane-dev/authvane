package com.company.uaa.repository;

import com.company.uaa.model.User;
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
public interface UserRepository extends JpaRepository<User, UUID> {

    @Query("SELECT u FROM User u JOIN FETCH u.app JOIN FETCH u.tenant WHERE u.id = :id")
    Optional<User> findByIdWithAppAndTenant(@Param("id") UUID id);

    Optional<User> findByAppIdAndEmail(UUID appId, String email);

    Optional<User> findByTenantIdAndEmail(UUID tenantId, String email);

    List<User> findByTenantId(UUID tenantId);

    List<User> findByAppId(UUID appId);

    boolean existsByAppIdAndEmail(UUID appId, String email);

    boolean existsByTenantIdAndEmail(UUID tenantId, String email);

    long countByTenantId(UUID tenantId);

    @Query(
            """
        SELECT u FROM User u
        WHERE u.tenant.id = :tenantId
          AND (:query IS NULL OR :query = '' OR
               LOWER(u.email) LIKE LOWER(CONCAT('%', :query, '%')) OR
               LOWER(u.firstName) LIKE LOWER(CONCAT('%', :query, '%')) OR
               LOWER(u.lastName) LIKE LOWER(CONCAT('%', :query, '%')))
    """)
    Page<User> findUsersByTenantWithSearch(
            @Param("tenantId") UUID tenantId, @Param("query") String query, Pageable pageable);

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
}
