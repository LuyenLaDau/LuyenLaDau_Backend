#!/bin/bash
set -euo pipefail
: "${AUTHN_TOKEN:?Configure the Judge0 API token}"
: "${POSTGRES_PASSWORD:?Configure the Judge0 database password}"
: "${REDIS_PASSWORD:?Configure the Judge0 Redis password}"
if (( ${#AUTHN_TOKEN} < 32 || ${#POSTGRES_PASSWORD} < 24 || ${#REDIS_PASSWORD} < 24 )); then
    echo 'Judge0 requires a 32-character API token and 24-character database/Redis secrets.' >&2
    exit 1
fi
umask 077
# Judge0 sources this file. Bash %q quotes values, including shell metacharacters.
config=$(mktemp)
trap 'rm -f -- "$config"' EXIT
for key in AUTHN_TOKEN AUTHN_HEADER POSTGRES_HOST POSTGRES_PORT POSTGRES_DB POSTGRES_USER POSTGRES_PASSWORD REDIS_HOST REDIS_PORT REDIS_PASSWORD CPU_TIME_LIMIT MAX_CPU_TIME_LIMIT CPU_EXTRA_TIME WALL_TIME_LIMIT MAX_WALL_TIME_LIMIT MEMORY_LIMIT MAX_PROCESSES_AND_THREADS MAX_FILE_SIZE RAILS_MAX_THREADS COUNT; do
    if [[ -v "$key" ]]; then printf '%s=%q\n' "$key" "${!key}" >> "$config"; fi
done
printf '%s\n' 'ENABLE_NETWORK=false' 'ALLOW_ENABLE_NETWORK=false' 'ENABLE_CALLBACKS=false' 'ENABLE_ADDITIONAL_FILES=false' >> "$config"
sudo install -o "$(id -u)" -g "$(id -g)" -m 600 "$config" /api/judge0.conf
rm -f -- "$config"
trap - EXIT
exec /api/docker-entrypoint.sh "$@"
