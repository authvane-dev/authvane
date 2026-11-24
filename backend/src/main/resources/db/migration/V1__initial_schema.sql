-- ============================================================================
-- Authvane Server Initial Schema Migration (Flyway V1)
-- Matches Functional Design Specification (FDS) Section 2
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS citext;
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- UUID version 7 (RFC 9562) generator for PostgreSQL 16.
-- Takes a random version 4 UUID, overwrites the first 48 bits with the Unix epoch in
-- milliseconds and turns the version nibble from 0100 into 0111. The variant bits of the
-- version 4 value are already 10.
CREATE OR REPLACE FUNCTION uuid_generate_v7() RETURNS uuid AS $$
    SELECT encode(
        set_bit(
            set_bit(
                overlay(
                    uuid_send(gen_random_uuid())
                    PLACING substring(
                        int8send(floor(extract(epoch FROM clock_timestamp()) * 1000)::bigint)
                        FROM 3)
                    FROM 1 FOR 6),
                52, 1),
            53, 1),
        'hex')::uuid;
$$ LANGUAGE sql VOLATILE;

-- 1. app_managers
CREATE TABLE app_managers (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    email CITEXT NOT NULL UNIQUE,
    password_hash VARCHAR(255),
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    status VARCHAR(30) NOT NULL,
    email_verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    updated_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM'
);

-- 2. apps
CREATE TABLE apps (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    slug VARCHAR(100) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    description TEXT,
    email_link_base_url VARCHAR(500),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    updated_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM'
);

-- 3. app_memberships
CREATE TABLE app_memberships (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    app_id UUID NOT NULL REFERENCES apps(id) ON DELETE RESTRICT,
    app_manager_id UUID NOT NULL REFERENCES app_managers(id) ON DELETE RESTRICT,
    is_primary_owner BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL,
    invited_by UUID REFERENCES app_managers(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    updated_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    CONSTRAINT uq_app_manager UNIQUE (app_id, app_manager_id)
);

CREATE UNIQUE INDEX idx_single_primary_owner 
    ON app_memberships (app_id) 
    WHERE is_primary_owner = TRUE;

-- 4. signing_keys
CREATE TABLE signing_keys (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    app_id UUID REFERENCES apps(id) ON DELETE RESTRICT,
    kid VARCHAR(64) NOT NULL UNIQUE,
    algorithm VARCHAR(10) NOT NULL DEFAULT 'RS256',
    public_key TEXT NOT NULL,
    private_key_encrypted TEXT NOT NULL,
    status VARCHAR(20) NOT NULL,
    activated_at TIMESTAMPTZ NOT NULL,
    retired_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    updated_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM'
);

CREATE UNIQUE INDEX idx_single_active_signing_key 
    ON signing_keys (app_id) NULLS NOT DISTINCT 
    WHERE status = 'ACTIVE';

-- 5. clients
CREATE TABLE clients (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    app_id UUID NOT NULL REFERENCES apps(id) ON DELETE RESTRICT,
    client_id VARCHAR(100) NOT NULL UNIQUE,
    client_secret_hash VARCHAR(255),
    name VARCHAR(150) NOT NULL,
    client_type VARCHAR(30) NOT NULL,
    allowed_origins JSONB NOT NULL DEFAULT '[]',
    is_built_in BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    updated_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    CONSTRAINT uq_client_app UNIQUE (id, app_id),
    CONSTRAINT chk_client_secret_matches_type CHECK (
        (client_type = 'CONFIDENTIAL' AND client_secret_hash IS NOT NULL) OR
        (client_type = 'PUBLIC' AND client_secret_hash IS NULL)
    )
);

-- 6. permissions
CREATE TABLE permissions (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    app_id UUID NOT NULL REFERENCES apps(id) ON DELETE RESTRICT,
    name VARCHAR(150) NOT NULL,
    group_name VARCHAR(100) NOT NULL,
    description VARCHAR(255),
    endpoints JSONB NOT NULL DEFAULT '[]',
    source VARCHAR(20) NOT NULL,
    registered_by_client_id UUID REFERENCES clients(id) ON DELETE SET NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    updated_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    CONSTRAINT uq_permission_app_name UNIQUE (app_id, name),
    CONSTRAINT uq_permission_app_id UNIQUE (id, app_id)
);

-- 7. role_templates
CREATE TABLE role_templates (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    app_id UUID NOT NULL REFERENCES apps(id) ON DELETE RESTRICT,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    updated_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    CONSTRAINT uq_role_template_app_name UNIQUE (app_id, name),
    CONSTRAINT uq_role_template_app_id UNIQUE (id, app_id)
);

-- role_template_permissions
CREATE TABLE role_template_permissions (
    role_template_id UUID NOT NULL,
    permission_id UUID NOT NULL,
    app_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    PRIMARY KEY (role_template_id, permission_id),
    CONSTRAINT fk_rtp_template FOREIGN KEY (role_template_id, app_id)
        REFERENCES role_templates(id, app_id) ON DELETE CASCADE,
    CONSTRAINT fk_rtp_permission FOREIGN KEY (permission_id, app_id)
        REFERENCES permissions(id, app_id) ON DELETE RESTRICT
);

-- 8. tenants (without default_role_id FK initially to allow roles table creation)
CREATE TABLE tenants (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    app_id UUID NOT NULL REFERENCES apps(id) ON DELETE RESTRICT,
    slug VARCHAR(100) NOT NULL,
    name VARCHAR(150) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    self_registration_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    default_role_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    updated_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    CONSTRAINT uq_tenant_app_slug UNIQUE (app_id, slug),
    CONSTRAINT uq_tenant_app_id UNIQUE (id, app_id)
);

-- 9. roles
CREATE TABLE roles (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    app_id UUID NOT NULL,
    tenant_id UUID NOT NULL,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(255),
    is_built_in BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    updated_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    CONSTRAINT fk_role_tenant FOREIGN KEY (tenant_id, app_id)
        REFERENCES tenants(id, app_id) ON DELETE RESTRICT,
    CONSTRAINT uq_role_tenant_name UNIQUE (tenant_id, name),
    CONSTRAINT uq_role_tenant_id UNIQUE (id, tenant_id),
    CONSTRAINT uq_role_app_id UNIQUE (id, app_id)
);

-- Circular FK: tenants.default_role_id -> roles
ALTER TABLE tenants ADD CONSTRAINT fk_tenant_default_role
    FOREIGN KEY (default_role_id, id)
    REFERENCES roles (id, tenant_id)
    ON DELETE SET NULL (default_role_id);

-- 10. role_permissions
CREATE TABLE role_permissions (
    role_id UUID NOT NULL,
    permission_id UUID NOT NULL,
    app_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    PRIMARY KEY (role_id, permission_id),
    CONSTRAINT fk_rp_role FOREIGN KEY (role_id, app_id)
        REFERENCES roles(id, app_id) ON DELETE CASCADE,
    CONSTRAINT fk_rp_permission FOREIGN KEY (permission_id, app_id)
        REFERENCES permissions(id, app_id) ON DELETE RESTRICT
);

-- 11. users
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    app_id UUID NOT NULL,
    tenant_id UUID NOT NULL,
    email CITEXT NOT NULL,
    password_hash VARCHAR(255),
    first_name VARCHAR(100),
    last_name VARCHAR(100),
    status VARCHAR(30) NOT NULL,
    email_verified_at TIMESTAMPTZ,
    metadata JSONB NOT NULL DEFAULT '{}',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    updated_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    CONSTRAINT fk_user_tenant FOREIGN KEY (tenant_id, app_id)
        REFERENCES tenants(id, app_id) ON DELETE RESTRICT,
    CONSTRAINT uq_user_app_email UNIQUE (app_id, email),
    CONSTRAINT uq_user_tenant_id UNIQUE (id, tenant_id)
);

-- 12. user_roles
CREATE TABLE user_roles (
    user_id UUID NOT NULL,
    role_id UUID NOT NULL,
    tenant_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100) NOT NULL DEFAULT 'SYSTEM',
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_ur_user FOREIGN KEY (user_id, tenant_id)
        REFERENCES users(id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_ur_role FOREIGN KEY (role_id, tenant_id)
        REFERENCES roles(id, tenant_id) ON DELETE CASCADE
);

-- 13. refresh_tokens
CREATE TABLE refresh_tokens (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    family_id UUID NOT NULL,
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    user_id UUID,
    app_manager_id UUID REFERENCES app_managers(id) ON DELETE CASCADE,
    app_id UUID REFERENCES apps(id) ON DELETE RESTRICT,
    tenant_id UUID,
    client_id UUID REFERENCES clients(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    revoked_reason VARCHAR(30),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_rt_user FOREIGN KEY (user_id, tenant_id)
        REFERENCES users(id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT chk_refresh_token_single_owner CHECK (
        (user_id IS NOT NULL AND app_manager_id IS NULL AND app_id IS NOT NULL AND tenant_id IS NOT NULL AND client_id IS NOT NULL) OR
        (user_id IS NULL AND app_manager_id IS NOT NULL AND app_id IS NULL AND tenant_id IS NULL AND client_id IS NULL)
    )
);

-- 14. verification_tokens
CREATE TABLE verification_tokens (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    token_type VARCHAR(30) NOT NULL,
    user_id UUID REFERENCES users(id) ON DELETE CASCADE,
    app_manager_id UUID REFERENCES app_managers(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_verification_token_single_owner CHECK (
        (user_id IS NOT NULL AND app_manager_id IS NULL) OR
        (user_id IS NULL AND app_manager_id IS NOT NULL)
    )
);

-- 15. audit_events
CREATE TABLE audit_events (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    app_id UUID,
    tenant_id UUID,
    actor VARCHAR(100) NOT NULL,
    event_type VARCHAR(50) NOT NULL,
    target_type VARCHAR(30),
    target_id UUID,
    details JSONB NOT NULL DEFAULT '{}',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ============================================================================
-- Performance Indexes for Foreign Keys and Lookups
-- ============================================================================

CREATE INDEX idx_app_memberships_manager ON app_memberships (app_manager_id);
CREATE INDEX idx_clients_app_id ON clients (app_id);
CREATE INDEX idx_permissions_app_id ON permissions (app_id);
CREATE INDEX idx_role_templates_app_id ON role_templates (app_id);
CREATE INDEX idx_tenants_app_id ON tenants (app_id);
CREATE INDEX idx_roles_tenant_id ON roles (tenant_id);
CREATE INDEX idx_roles_app_id ON roles (app_id);
CREATE INDEX idx_users_tenant_id ON users (tenant_id);
CREATE INDEX idx_users_app_id ON users (app_id);
CREATE INDEX idx_refresh_tokens_family_id ON refresh_tokens (family_id);
CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_manager_id ON refresh_tokens (app_manager_id);
CREATE INDEX idx_verification_tokens_user_id ON verification_tokens (user_id);
CREATE INDEX idx_verification_tokens_manager_id ON verification_tokens (app_manager_id);
CREATE INDEX idx_audit_events_app_tenant ON audit_events (app_id, tenant_id);
CREATE INDEX idx_audit_events_created_at ON audit_events (created_at);

