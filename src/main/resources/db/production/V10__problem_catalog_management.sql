-- Retain historical submissions while removing deleted exercises from the catalog.
ALTER TABLE problems ADD COLUMN IF NOT EXISTS deleted_at timestamp;
CREATE INDEX IF NOT EXISTS idx_problems_active_status ON problems(status) WHERE deleted_at IS NULL;

-- Separate from legacy #001 seed codes. PostgreSQL sequences prevent collisions
-- between concurrent creates; never reset an existing sequence on restart.
DO $$
DECLARE next_code bigint;
BEGIN
    IF to_regclass('problem_code_seq') IS NULL THEN
        SELECT COALESCE(MAX(substring(code FROM 3)::bigint), 0) + 1 INTO next_code
        FROM problems WHERE code ~ '^BT[0-9]{1,8}$';
        EXECUTE format('CREATE SEQUENCE problem_code_seq AS bigint MINVALUE 1 MAXVALUE 99999999 START WITH %s', next_code);
    END IF;
END $$;
