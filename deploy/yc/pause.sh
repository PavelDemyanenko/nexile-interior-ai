#!/usr/bin/env bash
# Stops the VM and the PostgreSQL/Redis clusters to save money between test sessions (disks and the IP stay,
# and are still billed; compute is not). resume.sh starts everything again.
. "$(dirname "$0")/lib.sh"
require_yc
log "Stopping VM $(state_get vm_name)"; yc compute instance stop --name "$(state_get vm_name)" >/dev/null || true
log "Stopping Redis"; yc managed-redis cluster stop --name "$(state_get redis_name)" >/dev/null || true
log "Stopping PostgreSQL"; yc managed-postgresql cluster stop --name "$(state_get pg_names)" >/dev/null || true
log "Paused. Run resume.sh to start again (clusters take a few minutes)."
