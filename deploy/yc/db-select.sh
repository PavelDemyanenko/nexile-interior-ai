#!/usr/bin/env bash
# Read-only query against the cloud database (single SELECT, run in a read-only session over the VM).
#   ENV=test ./db-select.sh "select email, credits from designgen.app_user where email = 'a@b.c'"
# Guards: statement must start with SELECT and contain no ';'; the session is also forced read-only
# (default_transaction_read_only=on), so even a crafted statement cannot write. Never prints credentials.
. "$(dirname "$0")/lib.sh"
require_yc; need ssh base64
SQL="${1:-}"; [ -n "$SQL" ] || die "usage: db-select.sh \"select ...\""
case "$SQL" in *\;*) die "';' is not allowed (single statement only)";; esac
shopt -s nocasematch
[[ "$SQL" =~ ^[[:space:]]*select[[:space:]] ]] || die "only SELECT statements are allowed"
shopt -u nocasematch
SQL_B64="$(printf '%s' "$SQL" | base64 -w0)"
vm_ssh 'sudo bash -s' <<REMOTE
set -e
# read ONE value instead of sourcing the file: other entries (e.g. a mailbox password with '&') are not shell-safe
export PGPASSWORD="\$(sed -n 's/^YC_POSTGRES_PASSWORD_PROD=//p' /run/designgen/app.env)" PGSSLMODE=$(pg_sslmode) PGOPTIONS='-c default_transaction_read_only=on'
printf '%s' '$SQL_B64' | base64 -d | psql -h $(state_get pg_host) -p $(pg_port) -U $(state_get db_user) -d $(state_get db_name) -X -v ON_ERROR_STOP=1
REMOTE
