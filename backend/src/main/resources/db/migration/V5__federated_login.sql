-- ============================================================================
-- Federated Login (Identity Brokering) V1 Schema Migration (Flyway V5)
-- ============================================================================

CREATE TABLE identity_providers (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    app_id UUID NOT NULL REFERENCES apps(id) ON DELETE RESTRICT,
    alias VARCHAR(100) NOT NULL,
    display_name VARCHAR(150) NOT NULL,
    provider_type VARCHAR(30) NOT NULL,
    issuer VARCHAR(500) NOT NULL,
    authorization_endpoint VARCHAR(1000) NOT NULL,
    token_endpoint VARCHAR(1000) NOT NULL,
    jwks_uri VARCHAR(1000) NOT NULL,
    end_session_endpoint VARCHAR(1000),
    client_id VARCHAR(255) NOT NULL,
    client_secret_encrypted TEXT,
    scopes VARCHAR(500) NOT NULL DEFAULT 'openid email profile',
    email_verified_claim VARCHAR(100) NOT NULL DEFAULT 'email_verified',
    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    updated_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    CONSTRAINT uq_identity_provider_app_alias UNIQUE (app_id, alias),
    CONSTRAINT uq_identity_provider_app_id UNIQUE (id, app_id),
    CONSTRAINT chk_identity_provider_enabled_requires_secret CHECK (
        enabled = FALSE OR (client_secret_encrypted IS NOT NULL AND client_secret_encrypted <> '')
    )
);

CREATE TABLE user_identities (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    app_id UUID NOT NULL REFERENCES apps(id) ON DELETE RESTRICT,
    identity_provider_id UUID NOT NULL REFERENCES identity_providers(id) ON DELETE RESTRICT,
    provider_subject VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_identity_provider_subject UNIQUE (identity_provider_id, provider_subject),
    CONSTRAINT uq_user_identity_user_provider UNIQUE (user_id, identity_provider_id)
);

CREATE TABLE federated_login_attempts (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    app_id UUID NOT NULL REFERENCES apps(id) ON DELETE RESTRICT,
    identity_provider_id UUID NOT NULL REFERENCES identity_providers(id) ON DELETE CASCADE,
    client_id UUID NOT NULL REFERENCES clients(id) ON DELETE CASCADE,
    state_hash VARCHAR(128) NOT NULL UNIQUE,
    provider_nonce VARCHAR(128) NOT NULL,
    provider_code_verifier_encrypted TEXT NOT NULL,
    client_redirect_uri VARCHAR(2048) NOT NULL,
    client_state VARCHAR(512) NOT NULL,
    client_code_challenge VARCHAR(255) NOT NULL,
    tenant_slug VARCHAR(100),
    status VARCHAR(30) NOT NULL,
    user_id UUID REFERENCES users(id) ON DELETE CASCADE,
    exchange_code_hash VARCHAR(128) UNIQUE,
    refresh_token_family_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL,
    exchange_expires_at TIMESTAMPTZ
);

ALTER TABLE clients
    ADD COLUMN allowed_redirect_uris JSONB NOT NULL DEFAULT '[]';

ALTER TABLE refresh_tokens
    ADD COLUMN identity_provider_id UUID REFERENCES identity_providers(id) ON DELETE SET NULL;

CREATE INDEX idx_identity_providers_app_id ON identity_providers (app_id);
CREATE INDEX idx_user_identities_user_id ON user_identities (user_id);
CREATE INDEX idx_user_identities_app_id ON user_identities (app_id);
CREATE INDEX idx_user_identities_provider_id ON user_identities (identity_provider_id);
CREATE INDEX idx_federated_attempts_created_at ON federated_login_attempts (created_at);
CREATE INDEX idx_federated_attempts_expires_at ON federated_login_attempts (expires_at);
CREATE INDEX idx_federated_attempts_provider_id ON federated_login_attempts (identity_provider_id);
CREATE INDEX idx_refresh_tokens_identity_provider_id ON refresh_tokens (identity_provider_id);
