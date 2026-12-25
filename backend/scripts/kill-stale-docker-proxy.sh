#!/bin/bash
# scripts/kill-stale-docker-proxy.sh
#
# Lightweight, targeted fix for the same class of bug diagnosed by
# fix-docker-proxy.sh: a `docker-proxy` process still forwarding a host port
# to a container IP that no longer belongs to ANY currently running
# container (leftover from a docker network being recreated - the network's
# subnet gets reassigned, e.g. 172.19.0.0/16 -> 172.18.0.0/16, but the old
# proxy process is never cleaned up and keeps "owning" the host port).
#
# Symptoms:
#   - `docker ps` / `docker inspect` show the container healthy and correct
#   - Requests to the published host port silently fail (connection reset,
#     404 NoSuchKey from MinIO, empty responses, etc.) - traffic is going to
#     a dead IP, not to the real container
#   - `docker compose restart <service>` / even `--force-recreate` does NOT
#     fix it: the stale proxy is still holding the OS-level socket, so
#     Docker never rebinds a fresh one for the recreated container
#
# What this script does differently from `fix-docker-proxy.sh --fix`:
#   fix-docker-proxy.sh's fix is a full hammer - stop docker-compose, stop
#   the ENTIRE Docker daemon, delete local-kv.db, restart the daemon, bring
#   the whole stack back up. That works, but is slow and disruptive.
#   This script instead: kills ONLY the specific stale docker-proxy PID(s)
#   (requires sudo - docker-proxy runs as root) and then restarts ONLY the
#   container(s) that actually publish the now-freed port(s), which is
#   enough to make Docker rebind a correct proxy. Everything else in the
#   stack is left untouched.
#
# Usage:
#   ./scripts/kill-stale-docker-proxy.sh          # detect + kill + restart
#   ./scripts/kill-stale-docker-proxy.sh --check  # detect only, no changes
#
# If this script reports nothing stale but the port is still misbehaving,
# fall back to the heavier `./scripts/fix-docker-proxy.sh --fix`.

set -euo pipefail

CHECK_ONLY=0
for arg in "$@"; do
  case "$arg" in
    --check|-c) CHECK_ONLY=1 ;;
    -h|--help)
      cat <<EOF
Usage: $0 [--check]
  --check, -c   Detect stale docker-proxy processes only, don't kill/restart anything.
  (no flag)     Detect, kill stale processes (sudo), and restart the affected container(s).
EOF
      exit 0
      ;;
    *) echo "Unknown argument: $arg" >&2; exit 1 ;;
  esac
done

echo "Collecting IPs of currently running containers..."
mapfile -t live_ips < <(
  docker ps -q | xargs -r -I{} docker inspect {} \
    --format '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{"\n"}}{{end}}' \
  | sort -u
)

is_live_ip() {
  local ip="$1"
  for live in "${live_ips[@]}"; do
    [[ "$ip" == "$live" ]] && return 0
  done
  return 1
}

echo "Scanning docker-proxy processes..."
declare -A stale_ports=()
found_any=0

while IFS= read -r line; do
  pid=$(awk '{print $2}' <<<"$line")
  host_port=$(grep -oP '(?<=-host-port )\S+' <<<"$line" || true)
  container_ip=$(grep -oP '(?<=-container-ip )\S+' <<<"$line" || true)
  [[ -z "$host_port" || -z "$container_ip" ]] && continue

  if ! is_live_ip "$container_ip"; then
    found_any=1
    echo "  STALE: pid=$pid host-port=$host_port -> dead container-ip=$container_ip (not on any running container)"
    stale_ports["$host_port"]=1
    if [[ "$CHECK_ONLY" -eq 0 ]]; then
      echo "    Killing pid $pid (requires sudo)..."
      sudo kill -9 "$pid"
    fi
  fi
done < <(ps aux | grep '[d]ocker-proxy')

if [[ "$found_any" -eq 0 ]]; then
  echo "No stale docker-proxy processes found - port forwarding looks correct."
  exit 0
fi

if [[ "$CHECK_ONLY" -eq 1 ]]; then
  echo ""
  echo "Run without --check to kill the above and restart the affected container(s)."
  exit 1
fi

for port in "${!stale_ports[@]}"; do
  container=$(docker ps --filter "publish=${port}" --format '{{.Names}}' | head -1)
  if [[ -n "$container" ]]; then
    echo "Restarting $container to rebind port $port..."
    docker restart "$container" >/dev/null
    echo "  Restarted $container."
  else
    echo "  WARNING: no running container currently publishes port $port - restart its service manually (docker compose up -d <service>)."
  fi
done

echo ""
echo "Done. Verify the affected port(s) respond correctly now."
