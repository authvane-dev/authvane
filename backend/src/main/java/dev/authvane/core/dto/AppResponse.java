package dev.authvane.core.dto;

import dev.authvane.core.model.AppStatus;
import dev.authvane.core.model.MfaPolicy;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AppResponse {
    private UUID id;
    private String slug;
    private String name;
    private String description;
    private String emailLinkBaseUrl;
    private String verifyEmailUrl;
    private String resetPasswordUrl;
    private String acceptInvitationUrl;
    private String turnstileSiteKey;
    private boolean turnstileEnabled;
    private MfaPolicy mfaPolicy;
    private AppStatus status;
    private boolean primaryOwner;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
