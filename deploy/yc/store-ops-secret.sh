#!/usr/bin/env bash
# Stores an operator-only secret (not readable by the VM's service account) in the Lockbox secret
# "designgen-ops", e.g. the root password of the VPS abroad:
#   printf '%s' "$PASSWORD" | ./store-ops-secret.sh vps_root_password
# The value comes from stdin so it never lands in shell history or `ps`.
. "$(dirname "$0")/lib.sh"
require_yc
KEY="${1:-}"; [ -n "$KEY" ] || die "usage: store-ops-secret.sh KEY   (value on stdin)"
VALUE="$(cat)"
PAYLOAD="$(KEY="$KEY" VALUE="$VALUE" python3 -c "import json,os; print(json.dumps([{'key': os.environ['KEY'], 'text_value': os.environ['VALUE']}]))")"
if yc lockbox secret get --name designgen-ops >/dev/null 2>&1; then
  yc lockbox secret add-version --name designgen-ops --payload "$PAYLOAD" >/dev/null
  log "Lockbox secret designgen-ops: entry $KEY updated"
else
  yc lockbox secret create --name designgen-ops --description "DesignGen operator secrets (not for the VM)" --payload "$PAYLOAD" >/dev/null
  log "Lockbox secret designgen-ops created with entry $KEY"
fi
