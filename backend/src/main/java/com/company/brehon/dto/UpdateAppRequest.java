package com.company.brehon.dto;

import com.company.brehon.model.AppStatus;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateAppRequest {

    @Size(max = 150)
    private String name;

    private String description;

    @ValidLinkBaseUrl
    @Size(max = 500)
    private String emailLinkBaseUrl;

    private AppStatus status;
}
