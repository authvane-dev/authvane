package com.company.uaa.repository;

import com.company.uaa.model.Tenant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TenantRepository extends JpaRepository<Tenant, UUID> {
    List<Tenant> findByAppId(UUID appId);
    Optional<Tenant> findByAppIdAndSlug(UUID appId, String slug);
}
