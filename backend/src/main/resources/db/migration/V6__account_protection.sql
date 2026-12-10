-- ============================================================================
-- Account-Based Attack Protection V1 Schema Migration (Flyway V6)
-- ============================================================================

ALTER TABLE app_managers
    ADD COLUMN failed_login_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN failed_login_window_started_at TIMESTAMPTZ,
    ADD COLUMN locked_until TIMESTAMPTZ,
    ADD COLUMN lockout_count INTEGER NOT NULL DEFAULT 0;

ALTER TABLE users
    ADD COLUMN failed_login_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN failed_login_window_started_at TIMESTAMPTZ,
    ADD COLUMN locked_until TIMESTAMPTZ,
    ADD COLUMN lockout_count INTEGER NOT NULL DEFAULT 0;

CREATE TABLE mail_throttle_events (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    throttle_key CHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_mail_throttle_events_key_created
    ON mail_throttle_events (throttle_key, created_at);

ALTER TABLE apps
    ADD COLUMN turnstile_site_key VARCHAR(100),
    ADD COLUMN turnstile_secret_key_encrypted TEXT,
    ADD CONSTRAINT chk_apps_turnstile_keys_pair CHECK (
        (turnstile_site_key IS NULL AND turnstile_secret_key_encrypted IS NULL)
        OR (turnstile_site_key IS NOT NULL AND turnstile_secret_key_encrypted IS NOT NULL)
    );
