package com.company.uaa.model.entity;

import com.company.uaa.model.core.BaseCreatedAuditableEntity;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Junction entity mapping a role template to an app catalog permission.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "role_template_permissions")
public class RoleTemplatePermission extends BaseCreatedAuditableEntity {

    @EmbeddedId
    @Builder.Default
    private RoleTemplatePermissionId id = new RoleTemplatePermissionId();

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("roleTemplateId")
    @JoinColumn(name = "role_template_id", nullable = false)
    private RoleTemplate roleTemplate;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("permissionId")
    @JoinColumn(name = "permission_id", nullable = false)
    private Permission permission;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "app_id", nullable = false)
    private App app;

    public RoleTemplatePermission(RoleTemplate roleTemplate, Permission permission, App app) {
        this.roleTemplate = roleTemplate;
        this.permission = permission;
        this.app = app;
        if (roleTemplate != null && permission != null) {
            this.id = new RoleTemplatePermissionId(roleTemplate.getId(), permission.getId());
        }
    }
}
