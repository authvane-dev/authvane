package com.authvane.core.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

/** Configured external OIDC identity provider scoped to an App. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "identity_providers")
public class IdentityProvider extends BaseAuditableEntity {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "app_id", nullable = false)
    private App app;

    @Column(name = "alias", nullable = false, length = 100, updatable = false)
    private String alias;

    @Column(name = "display_name", nullable = false, length = 150)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider_type", nullable = false, length = 30, updatable = false)
    private IdentityProviderType providerType;

    @Column(name = "issuer", nullable = false, length = 500)
    private String issuer;

    @Column(name = "authorization_endpoint", nullable = false, length = 1000)
    private String authorizationEndpoint;

    @Column(name = "token_endpoint", nullable = false, length = 1000)
    private String tokenEndpoint;

    @Column(name = "jwks_uri", nullable = false, length = 1000)
    private String jwksUri;

    @Column(name = "end_session_endpoint", length = 1000)
    private String endSessionEndpoint;

    @Column(name = "client_id", nullable = false, length = 255)
    private String clientId;

    @Column(name = "client_secret_encrypted")
    private String clientSecretEncrypted;

    @Column(name = "scopes", nullable = false, length = 500)
    @Builder.Default
    private String scopes = "openid email profile";

    @Column(name = "email_verified_claim", nullable = false, length = 100)
    @Builder.Default
    private String emailVerifiedClaim = "email_verified";

    @Column(name = "enabled", nullable = false)
    @Builder.Default
    private boolean enabled = false;
}
