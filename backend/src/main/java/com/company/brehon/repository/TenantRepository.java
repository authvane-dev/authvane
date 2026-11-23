package com.company.brehon.repository;

import com.company.brehon.model.Tenant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface TenantRepository extends JpaRepository<Tenant, UUID> {

    Optional<Tenant> findByAppIdAndSlug(UUID appId, String slug);

    List<Tenant> findByAppId(UUID appId);

    boolean existsByAppIdAndSlug(UUID appId, String slug);

    Page<Tenant> findByAppId(UUID appId, Pageable pageable);

    @Query(
            """
        SELECT t FROM Tenant t
        WHERE t.app.id = :appId
          AND (LOWER(t.name) LIKE :pattern ESCAPE '\\' OR LOWER(t.slug) LIKE :pattern ESCAPE '\\')
    """)
    Page<Tenant> searchByAppId(
            @Param("appId") UUID appId, @Param("pattern") String pattern, Pageable pageable);
}
