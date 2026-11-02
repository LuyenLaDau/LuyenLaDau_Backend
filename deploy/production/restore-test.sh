#!/bin/sh
set -eu
if [ "$#" -ne 2 ]; then echo 'Usage: restore-test.sh backup.dump new_restore_database' >&2; exit 1; fi
backup=$1
database=$2
case "$database" in restore_[a-z0-9_]*) ;; *) echo 'Target must be a NEW database beginning restore_.' >&2; exit 1 ;; esac
case "$database" in *[!a-z0-9_]*) echo 'Invalid database name.' >&2; exit 1 ;; esac
test -f "$backup"
here=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
# createdb fails if the destination exists. No existing database is dropped or overwritten.
docker compose --env-file "$here/.env.production" -f "$here/compose.production.yml" exec -T db \
    sh -ec 'export PGPASSWORD="$POSTGRES_PASSWORD"; exec createdb -U "$POSTGRES_USER" "$1"' -- "$database"
docker compose --env-file "$here/.env.production" -f "$here/compose.production.yml" exec -T db \
    sh -ec 'export PGPASSWORD="$POSTGRES_PASSWORD"; exec pg_restore -U "$POSTGRES_USER" -d "$1" --no-owner --no-acl --exit-on-error' -- "$database" < "$backup"
echo "Backup restored into isolated database: $database"
