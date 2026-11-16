package com.company.uaa.repository;

import com.company.uaa.model.entity.Tenant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TenantRepository extends JpaRepository<Tenant, UUID> {

    Optional<Tenant> findByAppIdAndSlug(UUID appId, String slug);

    List<Tenant> findByAppId(UUID appId);

    boolean existsByAppIdAndSlug(UUID appId, String slug);

    @Query("""
        SELECT t FROM Tenant t
        WHERE t.app.id = :appId
          AND (:query IS NULL OR :query = '' OR LOWER(t.name) LIKE LOWER(CONCAT('%', :query, '%')) OR LOWER(t.slug) LIKE LOWER(CONCAT('%', :query, '%')))
    """)
    Page<Tenant> searchTenants(
            @Param("appId") UUID appId,
            @Param("query") String query,
            Pageable pageable);
}
