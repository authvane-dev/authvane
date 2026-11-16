package com.company.uaa.repository;

import com.company.uaa.model.entity.RoleTemplatePermission;
import com.company.uaa.model.entity.RoleTemplatePermissionId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface RoleTemplatePermissionRepository extends JpaRepository<RoleTemplatePermission, RoleTemplatePermissionId> {

    List<RoleTemplatePermission> findByIdRoleTemplateId(UUID roleTemplateId);

    void deleteByIdRoleTemplateId(UUID roleTemplateId);

    boolean existsByIdPermissionId(UUID permissionId);
}
