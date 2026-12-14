package dev.authvane.core.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MeResponse {
    private String principalType;
    private String id;
    private String email;
    private String firstName;
    private String lastName;
    private String appId;
    private String appSlug;
    private String tenantId;
    private String tenantName;
    private List<String> roles;

    @JsonProperty("isTenantManager")
    private Boolean isTenantManager;

    private Boolean mfaEnabled;
}
