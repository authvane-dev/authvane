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
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

/** Ephemeral federated sign-in attempt connecting authorize, callback, and token exchange. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "federated_login_attempts")
public class FederatedLoginAttempt extends BaseCreatedAtEntity {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "app_id", nullable = false)
    private App app;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "identity_provider_id", nullable = false)
    private IdentityProvider identityProvider;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_id", nullable = false)
    private Client client;

    @Column(name = "state_hash", nullable = false, unique = true, length = 128, updatable = false)
    private String stateHash;

    @Column(name = "provider_nonce", nullable = false, length = 128)
    private String providerNonce;

    @Column(name = "provider_code_verifier_encrypted", nullable = false)
    private String providerCodeVerifierEncrypted;

    @Column(name = "client_redirect_uri", nullable = false, length = 2048)
    private String clientRedirectUri;

    @Column(name = "client_state", nullable = false, length = 512)
    private String clientState;

    @Column(name = "client_code_challenge", nullable = false, length = 255)
    private String clientCodeChallenge;

    @Column(name = "tenant_slug", length = 100)
    private String tenantSlug;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private FederatedLoginAttemptStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "exchange_code_hash", unique = true, length = 128)
    private String exchangeCodeHash;

    @Column(name = "refresh_token_family_id")
    private UUID refreshTokenFamilyId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "exchange_expires_at")
    private Instant exchangeExpiresAt;
}
