-- Keep the existing administrator. Never silently demote or delete accounts.
DO $$
BEGIN
    IF (SELECT count(*) FROM users WHERE role = 'ADMIN') > 1 THEN
        RAISE EXCEPTION 'Only one administrator is supported. Resolve existing ADMIN accounts before applying this migration.';
    END IF;
END
$$;

-- Disabled administrators still occupy the single administrator slot.
CREATE UNIQUE INDEX IF NOT EXISTS uq_users_single_admin ON users (role) WHERE role = 'ADMIN';
