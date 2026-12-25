#!/usr/bin/env bash
# Gives a registered account a role (default ADMIN) directly in the database - needed once for the operator:
# admin endpoints (/products/import, /products/backfill-embeddings, the manual-generation console).
#   ENV=test ./grant-role.sh someone@example.com [ADMIN]
. "$(dirname "$0")/lib.sh"
require_yc; need ssh
EMAIL="${1:-}"; ROLE="${2:-ADMIN}"; [ -n "$EMAIL" ] || die "usage: grant-role.sh EMAIL [ROLE]"
case "$EMAIL" in *[\'\;\"\\]*) die "suspicious e-mail";; esac
vm_ssh 'sudo bash -s' <<REMOTE
set -e
# read ONE value instead of sourcing the file: other entries (e.g. a mailbox password with '&') are not shell-safe
export PGPASSWORD="\$(sed -n 's/^YC_POSTGRES_PASSWORD_PROD=//p' /run/designgen/app.env)" PGSSLMODE=$(pg_sslmode)
psql -h $(state_get pg_host) -p $(pg_port) -U $(state_get db_user) -d $(state_get db_name) -tA <<'SQL'
INSERT INTO designgen.user_roles (user_id, role)
SELECT u.user_id, '$ROLE' FROM designgen.app_user u
WHERE u.email = '$EMAIL' AND NOT EXISTS (SELECT 1 FROM designgen.user_roles r WHERE r.user_id = u.user_id AND r.role = '$ROLE');
SELECT 'roles of $EMAIL: ' || coalesce(string_agg(r.role, ','), '(none - is the account registered?)')
FROM designgen.app_user u LEFT JOIN designgen.user_roles r ON r.user_id = u.user_id WHERE u.email = '$EMAIL';
SQL
REMOTE
log "Sign in again in the app so the new role is in your token."
