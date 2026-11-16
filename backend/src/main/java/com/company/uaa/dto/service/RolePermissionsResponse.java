package com.company.uaa.dto.service;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RolePermissionsResponse {

    @JsonValue
    private Map<UUID, List<String>> roles;

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static RolePermissionsResponse of(Map<UUID, List<String>> roles) {
        return new RolePermissionsResponse(roles);
    }
}
