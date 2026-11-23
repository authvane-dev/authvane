package com.company.brehon.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateRoleTemplateRequest {

    @Size(max = 100)
    private String name;

    @Size(max = 255)
    private String description;
}
