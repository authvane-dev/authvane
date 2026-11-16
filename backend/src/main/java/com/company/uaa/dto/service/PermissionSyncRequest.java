package com.company.uaa.dto.service;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PermissionSyncRequest {

    @NotNull
    @Size(max = 1000)
    private List<@Valid PermissionSyncItem> permissions;

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static PermissionSyncRequest fromList(List<PermissionSyncItem> permissions) {
        return new PermissionSyncRequest(permissions);
    }
}
