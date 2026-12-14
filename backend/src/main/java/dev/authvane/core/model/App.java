package dev.authvane.core.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

/** Independent product application on the platform. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "apps")
public class App extends BaseAuditableEntity {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "slug", nullable = false, unique = true, length = 100, updatable = false)
    private String slug;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "email_link_base_url", length = 500)
    private String emailLinkBaseUrl;

    @Column(name = "turnstile_site_key", length = 100)
    private String turnstileSiteKey;

    @Column(name = "turnstile_secret_key_encrypted", columnDefinition = "text")
    private String turnstileSecretKeyEncrypted;

    @Enumerated(EnumType.STRING)
    @Column(name = "mfa_policy", nullable = false, length = 20)
    @Builder.Default
    private MfaPolicy mfaPolicy = MfaPolicy.OPTIONAL;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private AppStatus status = AppStatus.ACTIVE;
}
