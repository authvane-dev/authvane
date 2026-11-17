-- Persist the session start time on every refresh token row so that the absolute
-- session lifetime survives the cleanup of expired rows.
ALTER TABLE refresh_tokens ADD COLUMN session_started_at TIMESTAMPTZ;

UPDATE refresh_tokens rt
SET session_started_at = f.min_created_at
FROM (
    SELECT family_id, MIN(created_at) AS min_created_at
    FROM refresh_tokens
    GROUP BY family_id
) f
WHERE rt.family_id = f.family_id;

ALTER TABLE refresh_tokens ALTER COLUMN session_started_at SET NOT NULL;

-- Support the scheduled cleanup jobs
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens (expires_at);
CREATE INDEX idx_verification_tokens_expires_at ON verification_tokens (expires_at);
