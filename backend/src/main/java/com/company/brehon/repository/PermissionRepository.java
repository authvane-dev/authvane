package com.company.brehon.repository;

import com.company.brehon.model.Permission;
import com.company.brehon.model.PermissionStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface PermissionRepository
        extends JpaRepository<Permission, UUID>, JpaSpecificationExecutor<Permission> {

    Optional<Permission> findByAppIdAndName(UUID appId, String name);

    List<Permission> findByAppId(UUID appId);

    List<Permission> findByAppIdAndStatus(UUID appId, PermissionStatus status);

    Page<Permission> findByAppIdAndStatus(UUID appId, PermissionStatus status, Pageable pageable);

    List<Permission> findByAppIdAndNameIn(UUID appId, Collection<String> names);

    List<Permission> findByAppIdAndRegisteredByClientId(UUID appId, UUID registeredByClientId);

    boolean existsByAppIdAndName(UUID appId, String name);
}
