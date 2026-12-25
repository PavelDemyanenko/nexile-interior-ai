#!/usr/bin/env bash
# Starts the PostgreSQL/Redis clusters and the VM again after pause.sh.
. "$(dirname "$0")/lib.sh"
require_yc
log "Starting PostgreSQL"; yc managed-postgresql cluster start --name "$(state_get pg_names)" >/dev/null || true
log "Starting Redis"; yc managed-redis cluster start --name "$(state_get redis_name)" >/dev/null || true
log "Starting VM $(state_get vm_name)"; yc compute instance start --name "$(state_get vm_name)" >/dev/null || true
log "Started. The app comes up by itself (systemd); check: curl -s https://$(state_get public_host)/actuator/health"
