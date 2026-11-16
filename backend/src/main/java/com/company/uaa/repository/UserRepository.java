package com.company.uaa.repository;

import com.company.uaa.model.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByAppIdAndEmail(UUID appId, String email);

    Optional<User> findByTenantIdAndEmail(UUID tenantId, String email);

    List<User> findByTenantId(UUID tenantId);

    List<User> findByAppId(UUID appId);

    boolean existsByAppIdAndEmail(UUID appId, String email);

    boolean existsByTenantIdAndEmail(UUID tenantId, String email);
}
