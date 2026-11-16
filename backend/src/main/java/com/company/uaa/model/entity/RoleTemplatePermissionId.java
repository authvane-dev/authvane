package com.company.uaa.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Embeddable
public class RoleTemplatePermissionId implements Serializable {

    @Column(name = "role_template_id", nullable = false)
    private UUID roleTemplateId;

    @Column(name = "permission_id", nullable = false)
    private UUID permissionId;
}
