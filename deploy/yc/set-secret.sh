#!/usr/bin/env bash
# Adds/updates ONE entry of the environment's Lockbox secret without touching the others.
# The value is read from stdin (or from a file with -f) so it never appears in the command line history:
#   printf '%s' 'the-value' | ENV=test ./set-secret.sh BILLING_CALLBACK_SECRET
#   ENV=test ./set-secret.sh -f ~/key.txt BILLING_CALLBACK_SECRET   # file contents (PEM headers/newlines stripped)
# Entries named file__<name> become files under /run/designgen/secrets/ on the VM, all others env vars.
. "$(dirname "$0")/lib.sh"
require_yc
FILE=""
if [ "${1:-}" = "-f" ]; then FILE="$2"; shift 2; fi
KEY="${1:-}"; [ -n "$KEY" ] || die "usage: set-secret.sh [-f file] KEY   (value on stdin)"
LOCKBOX_ID="$(state_get lockbox_secret_id)"; [ -n "$LOCKBOX_ID" ] || die "no Lockbox secret in $STATE_FILE - run provision.sh first"
if [ -n "$FILE" ]; then VALUE="$(cat "$FILE")"; else VALUE="$(cat)"; fi
case "$KEY" in *PRIVATE_KEY) VALUE="$(printf '%s' "$VALUE" | grep -v -- '-----' | tr -d '\r\n ')";; esac
PAYLOAD="$(KEY="$KEY" VALUE="$VALUE" python3 -c "import json,os; print(json.dumps([{'key': os.environ['KEY'], 'text_value': os.environ['VALUE']}]))")"
yc lockbox secret add-version --id "$LOCKBOX_ID" --payload "$PAYLOAD" >/dev/null
log "Lockbox entry $KEY updated (new secret version). Restart the app to pick it up: ansible-playbook playbooks/deploy.yml -e restart_only=true"
