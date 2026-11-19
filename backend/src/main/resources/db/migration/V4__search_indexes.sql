CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX idx_users_email_trgm ON users USING gin (lower(email::text) gin_trgm_ops);
CREATE INDEX idx_users_first_name_trgm ON users USING gin (lower(first_name) gin_trgm_ops);
CREATE INDEX idx_users_last_name_trgm ON users USING gin (lower(last_name) gin_trgm_ops);
CREATE INDEX idx_tenants_name_trgm ON tenants USING gin (lower(name) gin_trgm_ops);
CREATE INDEX idx_tenants_slug_trgm ON tenants USING gin (lower(slug) gin_trgm_ops);
