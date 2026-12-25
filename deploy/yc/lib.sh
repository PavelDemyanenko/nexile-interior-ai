#!/usr/bin/env bash
# Shared helpers for the deploy/yc scripts. Source it: `. "$(dirname "$0")/lib.sh"`.
# Never prints secrets: values that are secret are only ever written to Lockbox or to 0600 files.
set -euo pipefail

YC_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$YC_DIR/../.." && pwd)"
ENV_NAME="${ENV:-test}"
STATE_DIR="$YC_DIR/.state"
STATE_FILE="$STATE_DIR/$ENV_NAME.json"
mkdir -p "$STATE_DIR"

# --- defaults, overridable in env/<name>.env or the environment -------------------------------
[ -f "$YC_DIR/env/$ENV_NAME.env" ] && . "$YC_DIR/env/$ENV_NAME.env"
FOLDER_ID="${FOLDER_ID:-$(yc config get folder-id 2>/dev/null || true)}"
ZONE="${ZONE:-ru-central1-a}"
PREFIX="${PREFIX:-designgen-$ENV_NAME}"
PG_VERSION="${PG_VERSION:-16}"
PG_PRESET="${PG_PRESET:-b2.medium}"
PG_DISK_GB="${PG_DISK_GB:-10}"
REDIS_VERSION="${REDIS_VERSION:-7.2-valkey}"
REDIS_PRESET="${REDIS_PRESET:-b3-c1-m4}"
REDIS_DISK_GB="${REDIS_DISK_GB:-16}"
VM_CORES="${VM_CORES:-2}"
VM_MEMORY_GB="${VM_MEMORY_GB:-4}"
VM_DISK_GB="${VM_DISK_GB:-30}"
DB_NAME="${DB_NAME:-design_gen}"
DB_USER="${DB_USER:-designgen}"
SUBNET_RANGE="${SUBNET_RANGE:-10.10.0.0/24}"
SSH_KEY="${SSH_KEY:-$HOME/.ssh/designgen-$ENV_NAME}"
VPS_HOST="${VPS_HOST:-}"
if [ "$ENV_NAME" = "prod" ]; then DELETION_PROTECTION="${DELETION_PROTECTION:-true}"; else DELETION_PROTECTION="${DELETION_PROTECTION:-false}"; fi

MQ_ENDPOINT="https://message-queue.api.cloud.yandex.net"
S3_ENDPOINT="https://storage.yandexcloud.net"
REGION="ru-central1"

log()  { printf '\033[0;32m[%s]\033[0m %s\n' "$(date +%H:%M:%S)" "$*"; }
warn() { printf '\033[1;33m[%s] WARN:\033[0m %s\n' "$(date +%H:%M:%S)" "$*" >&2; }
die()  { printf '\033[0;31m[%s] ERROR:\033[0m %s\n' "$(date +%H:%M:%S)" "$*" >&2; exit 1; }

need() { for c in "$@"; do command -v "$c" >/dev/null 2>&1 || die "'$c' is required but not installed"; done; }

# --- state: non-secret ids/addresses of the environment, in .state/<env>.json -------------------
state_get() { python3 - "$STATE_FILE" "$1" <<'PY'
import json, sys, os
p, k = sys.argv[1], sys.argv[2]
d = json.load(open(p)) if os.path.exists(p) else {}
v = d.get(k, "")
print(v if v is not None else "")
PY
}
state_set() { python3 - "$STATE_FILE" "$1" "$2" <<'PY'
import json, sys, os
p, k, v = sys.argv[1], sys.argv[2], sys.argv[3]
d = json.load(open(p)) if os.path.exists(p) else {}
d[k] = v
json.dump(d, open(p, "w"), indent=2, sort_keys=True)
PY
}

# --- SSH to the VM ------------------------------------------------------------------------------
# Some home/mobile networks in Russia drop traffic to arbitrary cloud addresses (seen with 22/80/443 of a fresh VM)
# while the VPS abroad reaches it fine, so by default SSH goes through the VPS as a jump host (SSH_VIA_VPS=0: direct).
vm_ssh_args() {
  VM_SSH_ARGS=(-i "$(state_get ssh_key)" -o StrictHostKeyChecking=accept-new -o ConnectTimeout=15)
  local jump; jump="$(state_get ssh_jump)"
  if [ -n "$jump" ]; then
    VM_SSH_ARGS+=(-o "ProxyCommand=ssh -i $(state_get ssh_jump_key) -o StrictHostKeyChecking=accept-new -o BatchMode=yes -W %h:%p -q $jump")
  fi
}
vm_ssh() { vm_ssh_args; ssh "${VM_SSH_ARGS[@]}" "ubuntu@$(state_get public_ip)" "$@"; }
vm_scp() { vm_ssh_args; scp "${VM_SSH_ARGS[@]}" "$@"; }

# --- misc -------------------------------------------------------------------------------------
# A random URL/shell-safe secret of $1 characters (default 32).
rand_secret() { openssl rand -base64 48 | tr -dc 'A-Za-z0-9' | head -c "${1:-32}"; }

# Prints the first field of a `yc ... --format json` result: json_field '<jq-like python expr on d>'
jget() { python3 -c "import json,sys; d=json.load(sys.stdin); print($1)"; }

require_yc() {
  need yc python3 openssl
  [ -n "$FOLDER_ID" ] || die "no folder id: run 'yc init' or set FOLDER_ID"
}

# PostgreSQL endpoint: Managed (pooler :6432, TLS) or the container on the VM (pg_host=127.0.0.1, :5432, no TLS)
pg_port() { [ "$(state_get pg_host)" = "127.0.0.1" ] && echo 5432 || echo 6432; }
pg_sslmode() { [ "$(state_get pg_host)" = "127.0.0.1" ] && echo disable || echo require; }
