#!/usr/bin/env bash
# Off-cloud backup of the PostgreSQL that runs as a container on the VM (pg_host=127.0.0.1) - there is no managed PITR any more.
#   ENV=test ./pg-local-backup.sh            # streams a pg_dump (custom format) to ~/designgen-release-vault/pg-backups/, keeps the last 14
# Needs SSH to the VM (security group rule 22/tcp for your current IP). Nothing is written on the VM: the dump goes over the SSH pipe.
# The archive is checked with pg_restore --list (needs docker + the pgvector image) so an empty or broken file is never kept.
. "$(dirname "$0")/lib.sh"
require_yc; need ssh docker
OUT="${BACKUP_DIR:-$HOME/designgen-release-vault/pg-backups}"; KEEP="${BACKUP_KEEP:-14}"
umask 077; mkdir -p "$OUT"; chmod 700 "$OUT"
FILE="$OUT/design_gen-$(date -u +%Y%m%dT%H%MZ).dump"
vm_ssh 'bash -s' > "$FILE" <<'REMOTE'
PW="$(sudo sed -n 's/^YC_POSTGRES_PASSWORD_PROD=//p' /run/designgen/app.env)"
exec docker exec -e PGPASSWORD="$PW" designgen-postgres pg_dump -h 127.0.0.1 -U designgen -d design_gen -Fc --no-owner --no-privileges
REMOTE
TABLES="$(docker run --rm -v "$OUT:/d:ro" pgvector/pgvector:pg16 pg_restore -l "/d/$(basename "$FILE")" 2>/dev/null | grep -c 'TABLE DATA' || true)"
if [ "${TABLES:-0}" -lt 10 ]; then rm -f "$FILE"; die "dump is not a valid archive (tables with data: ${TABLES:-0}) - removed"; fi
chmod 600 "$FILE"
ls -1t "$OUT"/design_gen-*.dump 2>/dev/null | tail -n +"$((KEEP + 1))" | xargs -r rm -f
log "backup: $FILE ($(du -h "$FILE" | cut -f1), $TABLES tables with data); kept: $(ls -1 "$OUT"/design_gen-*.dump | wc -l)"
