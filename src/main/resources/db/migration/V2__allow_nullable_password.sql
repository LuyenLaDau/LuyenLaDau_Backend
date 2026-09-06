-- Google OAuth users do not have a password.
-- Allow NULL in the password column so these users can be persisted.
ALTER TABLE users ALTER COLUMN password DROP NOT NULL;
