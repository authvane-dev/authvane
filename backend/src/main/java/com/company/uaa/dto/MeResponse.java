package com.company.uaa.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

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
    private String tenantId;
    private List<String> roles;
}
