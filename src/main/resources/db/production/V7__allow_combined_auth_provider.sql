-- Accounts can use both Google OAuth and a local password. Older databases
-- still reject BOTH because Hibernate ddl-auto=update leaves CHECKs unchanged.
-- Flyway applies this replacement atomically; existing account data is retained.
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_auth_provider_check;
ALTER TABLE users ADD CONSTRAINT users_auth_provider_check
    CHECK (auth_provider IN ('LOCAL', 'GOOGLE', 'BOTH')) NOT VALID;
ALTER TABLE users VALIDATE CONSTRAINT users_auth_provider_check;
