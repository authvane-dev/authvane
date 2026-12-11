-- ============================================================================
-- Multi-Factor Authentication V1 Schema Migration (Flyway V7)
-- ============================================================================

ALTER TABLE apps
    ADD COLUMN mfa_policy VARCHAR(20) NOT NULL DEFAULT 'OPTIONAL',
    ADD CONSTRAINT chk_apps_mfa_policy CHECK (mfa_policy IN ('OFF', 'OPTIONAL', 'REQUIRED'));

CREATE TABLE mfa_factors (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    app_manager_id UUID REFERENCES app_managers (id) ON DELETE CASCADE,
    user_id UUID REFERENCES users (id) ON DELETE CASCADE,
    type VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    secret_encrypted TEXT NOT NULL,
    algorithm VARCHAR(10) NOT NULL,
    digits SMALLINT NOT NULL,
    period_seconds SMALLINT NOT NULL,
    last_used_step BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    confirmed_at TIMESTAMPTZ,
    CONSTRAINT chk_mfa_factors_single_owner CHECK (
        (app_manager_id IS NOT NULL AND user_id IS NULL)
        OR (app_manager_id IS NULL AND user_id IS NOT NULL)
    ),
    CONSTRAINT chk_mfa_factors_type CHECK (type IN ('TOTP')),
    CONSTRAINT chk_mfa_factors_status CHECK (status IN ('PENDING', 'ACTIVE')),
    CONSTRAINT chk_mfa_factors_algorithm CHECK (algorithm IN ('SHA1', 'SHA256', 'SHA512')),
    CONSTRAINT chk_mfa_factors_digits CHECK (digits IN (6, 8)),
    CONSTRAINT chk_mfa_factors_period_seconds CHECK (period_seconds IN (30, 60))
);

CREATE UNIQUE INDEX uq_mfa_factors_app_manager_active
    ON mfa_factors (app_manager_id)
    WHERE app_manager_id IS NOT NULL AND status = 'ACTIVE';

CREATE UNIQUE INDEX uq_mfa_factors_user_active
    ON mfa_factors (user_id)
    WHERE user_id IS NOT NULL AND status = 'ACTIVE';

CREATE UNIQUE INDEX uq_mfa_factors_app_manager_pending
    ON mfa_factors (app_manager_id)
    WHERE app_manager_id IS NOT NULL AND status = 'PENDING';

CREATE UNIQUE INDEX uq_mfa_factors_user_pending
    ON mfa_factors (user_id)
    WHERE user_id IS NOT NULL AND status = 'PENDING';

CREATE INDEX idx_mfa_factors_pending_created
    ON mfa_factors (created_at)
    WHERE status = 'PENDING';

CREATE TABLE mfa_recovery_codes (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    factor_id UUID NOT NULL REFERENCES mfa_factors (id) ON DELETE CASCADE,
    code_hash CHAR(64) NOT NULL,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_mfa_recovery_codes_factor_id
    ON mfa_recovery_codes (factor_id);

CREATE TABLE mfa_challenges (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    token_hash CHAR(64) NOT NULL UNIQUE,
    purpose VARCHAR(20) NOT NULL,
    app_manager_id UUID REFERENCES app_managers (id) ON DELETE CASCADE,
    user_id UUID REFERENCES users (id) ON DELETE CASCADE,
    app_id UUID REFERENCES apps (id) ON DELETE CASCADE,
    client_id UUID REFERENCES clients (id) ON DELETE CASCADE,
    identity_provider_id UUID REFERENCES identity_providers (id) ON DELETE SET NULL,
    federated_login_attempt_id UUID REFERENCES federated_login_attempts (id) ON DELETE SET NULL,
    login_method VARCHAR(30) NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_mfa_challenges_single_owner CHECK (
        (app_manager_id IS NOT NULL AND user_id IS NULL)
        OR (app_manager_id IS NULL AND user_id IS NOT NULL)
    ),
    CONSTRAINT chk_mfa_challenges_purpose CHECK (purpose IN ('VERIFY', 'ENROLL'))
);

CREATE INDEX idx_mfa_challenges_expires_at
    ON mfa_challenges (expires_at);

CREATE INDEX idx_mfa_challenges_consumed_at
    ON mfa_challenges (consumed_at)
    WHERE consumed_at IS NOT NULL;

CREATE INDEX idx_mfa_challenges_federated_attempt
    ON mfa_challenges (federated_login_attempt_id)
    WHERE federated_login_attempt_id IS NOT NULL;
