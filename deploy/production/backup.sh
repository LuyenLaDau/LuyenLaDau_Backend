#!/bin/sh
set -eu
umask 077
here=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
if [ "$#" -gt 1 ]; then echo 'Usage: backup.sh [backup_directory]' >&2; exit 1; fi
destination=${1:-"$here/backups"}
mkdir -p "$destination"
file="$destination/luyenladau-$(date -u +%Y%m%dT%H%M%SZ).dump"
if [ -e "$file" ]; then echo 'Backup target already exists.' >&2; exit 1; fi
if docker compose --env-file "$here/.env.production" -f "$here/compose.production.yml" exec -T db \
    sh -ec 'export PGPASSWORD="$POSTGRES_PASSWORD"; exec pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc --no-owner --no-acl' > "$file.tmp"; then
    mv "$file.tmp" "$file"
    echo "Database backup completed: $file"
else
    rm -f -- "$file.tmp"
    echo 'Backup failed.' >&2
    exit 1
fi
