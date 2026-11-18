CREATE TABLE mail_outbox (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v7(),
    recipient VARCHAR(320) NOT NULL,
    from_name VARCHAR(200),
    subject VARCHAR(500) NOT NULL,
    template_name VARCHAR(100) NOT NULL,
    variables_encrypted TEXT,
    status VARCHAR(20) NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL,
    last_error VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_mail_outbox_status CHECK (status IN ('PENDING', 'FAILED'))
);

CREATE INDEX idx_mail_outbox_due ON mail_outbox (next_attempt_at) WHERE status = 'PENDING';
