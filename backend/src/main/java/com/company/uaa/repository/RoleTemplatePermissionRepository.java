package com.company.uaa.repository;

import com.company.uaa.model.entity.RoleTemplatePermission;
import com.company.uaa.model.entity.RoleTemplatePermissionId;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RoleTemplatePermissionRepository
        extends JpaRepository<RoleTemplatePermission, RoleTemplatePermissionId> {

    List<RoleTemplatePermission> findByIdRoleTemplateId(UUID roleTemplateId);

    List<RoleTemplatePermission> findByIdRoleTemplateIdIn(Collection<UUID> roleTemplateIds);

    void deleteByIdRoleTemplateId(UUID roleTemplateId);

    boolean existsByIdPermissionId(UUID permissionId);
}
