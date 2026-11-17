package com.company.uaa.repository;

import com.company.uaa.model.entity.User;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByAppIdAndEmail(UUID appId, String email);

    Optional<User> findByTenantIdAndEmail(UUID tenantId, String email);

    List<User> findByTenantId(UUID tenantId);

    List<User> findByAppId(UUID appId);

    boolean existsByAppIdAndEmail(UUID appId, String email);

    boolean existsByTenantIdAndEmail(UUID tenantId, String email);

    long countByTenantId(UUID tenantId);

    @org.springframework.data.jpa.repository.Query(
            """
        SELECT u FROM User u
        WHERE u.tenant.id = :tenantId
          AND (:query IS NULL OR :query = '' OR
               LOWER(u.email) LIKE LOWER(CONCAT('%', :query, '%')) OR
               LOWER(u.firstName) LIKE LOWER(CONCAT('%', :query, '%')) OR
               LOWER(u.lastName) LIKE LOWER(CONCAT('%', :query, '%')))
    """)
    org.springframework.data.domain.Page<User> findUsersByTenantWithSearch(
            @org.springframework.data.repository.query.Param("tenantId") UUID tenantId,
            @org.springframework.data.repository.query.Param("query") String query,
            org.springframework.data.domain.Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
            """
        SELECT u.tenant.id, COUNT(u)
        FROM User u
        WHERE u.tenant.id IN :tenantIds
        GROUP BY u.tenant.id
    """)
    List<Object[]> countUsersByTenantIds(
            @org.springframework.data.repository.query.Param("tenantIds")
                    java.util.Collection<UUID> tenantIds);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(
            "DELETE FROM User u WHERE u.tenant.id = :tenantId")
    void deleteByTenantId(
            @org.springframework.data.repository.query.Param("tenantId") UUID tenantId);
}
