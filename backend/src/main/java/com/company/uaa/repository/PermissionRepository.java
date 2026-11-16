package com.company.uaa.repository;

import com.company.uaa.model.entity.Permission;
import com.company.uaa.model.enums.PermissionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PermissionRepository extends JpaRepository<Permission, UUID> {

    Optional<Permission> findByAppIdAndName(UUID appId, String name);

    List<Permission> findByAppId(UUID appId);

    List<Permission> findByAppIdAndStatus(UUID appId, PermissionStatus status);

    boolean existsByAppIdAndName(UUID appId, String name);
}
