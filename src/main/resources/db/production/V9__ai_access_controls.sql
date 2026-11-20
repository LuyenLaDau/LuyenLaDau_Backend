ALTER TABLE users ADD COLUMN IF NOT EXISTS ai_enabled boolean NOT NULL DEFAULT true;
CREATE TABLE IF NOT EXISTS ai_policy_settings (
    id integer PRIMARY KEY CHECK (id = 1),
    enabled boolean NOT NULL DEFAULT true
);
INSERT INTO ai_policy_settings (id, enabled) VALUES (1, true) ON CONFLICT (id) DO NOTHING;
