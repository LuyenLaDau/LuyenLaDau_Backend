-- Keep existing usernames unchanged. If legacy rows collide by case, resolve them
-- explicitly before migrating; silently renaming a login would break its owner.
CREATE UNIQUE INDEX IF NOT EXISTS uq_users_username_ci ON users (lower(username));
