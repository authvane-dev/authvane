package com.company.uaa.repository;

import com.company.uaa.model.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface RoleRepository extends JpaRepository<Role, UUID> {

    Optional<Role> findByTenantIdAndName(UUID tenantId, String name);

    List<Role> findByTenantId(UUID tenantId);

    List<Role> findByAppId(UUID appId);

    boolean existsByTenantIdAndName(UUID tenantId, String name);
}
