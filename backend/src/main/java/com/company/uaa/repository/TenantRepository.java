package com.company.uaa.repository;

import com.company.uaa.model.entity.Tenant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TenantRepository extends JpaRepository<Tenant, UUID> {

    Optional<Tenant> findByAppIdAndSlug(UUID appId, String slug);

    List<Tenant> findByAppId(UUID appId);

    boolean existsByAppIdAndSlug(UUID appId, String slug);
}
