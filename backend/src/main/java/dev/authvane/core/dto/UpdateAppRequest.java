package dev.authvane.core.dto;

import dev.authvane.core.model.AppStatus;
import dev.authvane.core.model.MfaPolicy;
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
    private MfaPolicy mfaPolicy;
}
