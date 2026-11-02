#!/bin/sh
set -eu
: "${DB_MIGRATION_PASSWORD:?}"
: "${DB_RUNTIME_PASSWORD:?}"
psql --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" --set=ON_ERROR_STOP=1 \
    --set=migration_password="$DB_MIGRATION_PASSWORD" --set=runtime_password="$DB_RUNTIME_PASSWORD" <<'SQL'
CREATE ROLE lld_migrator LOGIN PASSWORD :'migration_password';
CREATE ROLE lld_runtime LOGIN PASSWORD :'runtime_password';
ALTER SCHEMA public OWNER TO lld_migrator;
GRANT USAGE ON SCHEMA public TO lld_runtime;
ALTER DEFAULT PRIVILEGES FOR ROLE lld_migrator IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO lld_runtime;
ALTER DEFAULT PRIVILEGES FOR ROLE lld_migrator IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO lld_runtime;
CREATE EXTENSION IF NOT EXISTS vector;
SQL
