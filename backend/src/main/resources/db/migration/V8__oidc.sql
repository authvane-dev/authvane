-- =============================================================================
-- V8: OIDC Compatibility (Refresh Token Scope & MFA Challenge Scope/Nonce)
-- =============================================================================

ALTER TABLE refresh_tokens
    ADD COLUMN scope VARCHAR(200);

ALTER TABLE mfa_challenges
    ADD COLUMN scope VARCHAR(200),
    ADD COLUMN nonce VARCHAR(200);
