-- Additive upgrade for databases explicitly baselined at version 1. Existing history is preserved.
ALTER TABLE users ADD COLUMN IF NOT EXISTS enabled boolean NOT NULL DEFAULT true;
ALTER TABLE users ADD COLUMN IF NOT EXISTS disabled_reason varchar(500);
ALTER TABLE users ADD COLUMN IF NOT EXISTS disabled_at timestamptz;
ALTER TABLE users ADD COLUMN IF NOT EXISTS last_login_at timestamptz;
ALTER TABLE users ALTER COLUMN password DROP NOT NULL;
ALTER TABLE interview_sessions ALTER COLUMN user_id DROP NOT NULL;
ALTER TABLE problems ADD COLUMN IF NOT EXISTS status varchar(20) NOT NULL DEFAULT 'PUBLISHED';
ALTER TABLE problems ADD COLUMN IF NOT EXISTS version bigint NOT NULL DEFAULT 0;
ALTER TABLE question_bank ADD COLUMN IF NOT EXISTS status varchar(20) NOT NULL DEFAULT 'PUBLISHED';
ALTER TABLE question_bank ADD COLUMN IF NOT EXISTS version bigint NOT NULL DEFAULT 0;
ALTER TABLE question_bank ADD COLUMN IF NOT EXISTS fingerprint varchar(64);
CREATE UNIQUE INDEX IF NOT EXISTS uq_question_fingerprint ON question_bank(fingerprint);
ALTER TABLE account_email_jobs ADD COLUMN IF NOT EXISTS last_failure varchar(80);
CREATE TABLE IF NOT EXISTS admin_audit_events (
    id uuid PRIMARY KEY,
    actor_id bigint NOT NULL,
    action varchar(80) NOT NULL,
    target_type varchar(40) NOT NULL,
    target_id varchar(80) NOT NULL,
    before_state text,
    after_state text,
    created_at timestamptz NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_admin_audit_created ON admin_audit_events(created_at);
