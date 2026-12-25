#!/usr/bin/env bash
# Copies the CONTENT the app needs to work from the local stack into a deployed environment:
#   database : presets (design_preset + preset_* children) and the product catalog (product)
#   files    : the presets/ and products/ prefixes of the local MinIO bucket (their images)
# NOT copied: users, credits, subscriptions, tasks, generations, uploads, results - activity of test users.
# Embeddings are not copied either: they are rebuilt in the cloud through OpenRouter (see README), because
# vectors of different providers/task types must not be mixed.
#
#   ENV=test ./migrate-data.sh --db [--products-from CONTAINER]
#   ENV=test ./migrate-data.sh --files
#   ENV=test ./migrate-data.sh --verify
# --products-from: a local postgres container holding the catalog (default: the running designgen-postgres).
. "$(dirname "$0")/lib.sh"
require_yc
need docker ssh scp aws

LOCAL_PG="${LOCAL_PG:-designgen-postgres}"
LOCAL_PG_USER="${LOCAL_PG_USER:-design}"; LOCAL_DB="${LOCAL_DB:-design_gen}"
LOCAL_MINIO="${LOCAL_MINIO:-http://localhost:9000}"; LOCAL_BUCKET="${LOCAL_BUCKET:-designs}"
WORK="$STATE_DIR/data"; mkdir -p "$WORK"
VM_IP="$(state_get public_ip)"; SSH_KEY_FILE="$(state_get ssh_key)"
vm() { vm_ssh "$@"; }
PRESET_TABLES=(design_preset preset_gallery_images preset_color_palette preset_key_elements preset_remove_keywords)

# md5 over the rows of a table, ordered by all columns (works for tables with and without an id column)
table_checksum_sql() { echo "SELECT md5(coalesce(string_agg(t::text, '|' ORDER BY t::text), '')) || ' ' || count(*) FROM designgen.$1 t;"; }
local_sum() { docker exec -i "$1" psql -U "$LOCAL_PG_USER" -d "$LOCAL_DB" -tA -c "$(table_checksum_sql "$2")"; }
cloud_sum() { vm 'sudo bash -s' <<REMOTE
set -e
PGPASSWORD="\$(sed -n 's/^YC_POSTGRES_PASSWORD_PROD=//p' /run/designgen/app.env)" PGSSLMODE=$(pg_sslmode) psql -h $(state_get pg_host) -p $(pg_port) -U $(state_get db_user) -d $(state_get db_name) -tA -c "$(table_checksum_sql "$1")"
REMOTE
}

do_db() {
  local products_from="$LOCAL_PG"
  [ "${1:-}" = "--products-from" ] && products_from="$2"
  log "Dumping presets from $LOCAL_PG and products from $products_from"
  local args=(); for t in "${PRESET_TABLES[@]}"; do args+=(-t "designgen.$t"); done
  docker exec "$LOCAL_PG" pg_dump -U "$LOCAL_PG_USER" -d "$LOCAL_DB" --data-only --no-owner "${args[@]}" > "$WORK/presets.sql"
  docker exec "$products_from" pg_dump -U "$LOCAL_PG_USER" -d "$LOCAL_DB" --data-only --no-owner -t designgen.product > "$WORK/products.sql"
  # a newer local pg_dump emits settings the cloud server (PostgreSQL $PG_VERSION) does not know
  sed -i '/^SET transaction_timeout/d' "$WORK/presets.sql" "$WORK/products.sql"
  log "presets: $(grep -c '^[0-9]' "$WORK/presets.sql") data lines, products: $(grep -c '^[0-9]' "$WORK/products.sql") data lines"

  cat > "$WORK/load.sql" <<'SQL'
\set ON_ERROR_STOP on
BEGIN;
TRUNCATE designgen.preset_remove_keywords, designgen.preset_key_elements, designgen.preset_color_palette,
         designgen.preset_gallery_images, designgen.design_preset, designgen.product RESTART IDENTITY CASCADE;
\i /tmp/dgdata/presets.sql
\i /tmp/dgdata/products.sql
SELECT setval(pg_get_serial_sequence('designgen.design_preset', 'id'), (SELECT coalesce(max(id), 1) FROM designgen.design_preset));
SELECT setval(pg_get_serial_sequence('designgen.product', 'id'), (SELECT coalesce(max(id), 1) FROM designgen.product));
COMMIT;
SQL
  vm "rm -rf /tmp/dgdata && mkdir -p /tmp/dgdata"
  vm_scp -q "$WORK/presets.sql" "$WORK/products.sql" "$WORK/load.sql" "ubuntu@$VM_IP:/tmp/dgdata/"
  log "Loading into the cloud database (refuses to run if there are already generation tasks)"
  vm 'sudo bash -s' <<REMOTE
set -e
export PGPASSWORD="\$(sed -n 's/^YC_POSTGRES_PASSWORD_PROD=//p' /run/designgen/app.env)" PGSSLMODE=$(pg_sslmode)
P="psql -h $(state_get pg_host) -p $(pg_port) -U $(state_get db_user) -d $(state_get db_name)"
TASKS=\$(\$P -tA -c "select count(*) from designgen.design_task")
[ "\$TASKS" = "0" ] || [ "\${FORCE:-0}" = "1" ] || { echo "cloud DB already has \$TASKS tasks - TRUNCATE ... CASCADE would be unsafe (FORCE=1 to override)"; exit 1; }
\$P -f /tmp/dgdata/load.sql >/dev/null
rm -rf /tmp/dgdata
REMOTE
  log "Database content loaded"
}

do_files() {
  local sa_key sa_secret
  local payload; payload="$(yc lockbox payload get --id "$(state_get lockbox_secret_id)" --format json)"
  sa_key="$(echo "$payload" | python3 -c "import json,sys; print({x['key']:x.get('text_value') for x in json.load(sys.stdin)['entries']}['YC_STORAGE_ACCESS_KEY_PROD'])")"
  sa_secret="$(echo "$payload" | python3 -c "import json,sys; print({x['key']:x.get('text_value') for x in json.load(sys.stdin)['entries']}['YC_STORAGE_SECRET_KEY_PROD'])")"
  local dest_bucket; dest_bucket="$(state_get bucket)"
  local minio_key minio_secret
  minio_key="$(grep -E '^MINIO_ROOT_USER=' "$REPO_ROOT/.env" | cut -d= -f2-)"; minio_secret="$(grep -E '^MINIO_ROOT_PASSWORD=' "$REPO_ROOT/.env" | cut -d= -f2-)"
  for prefix in presets products; do
    mkdir -p "$WORK/files/$prefix"
    log "Downloading s3://$LOCAL_BUCKET/$prefix/ from local MinIO"
    AWS_ACCESS_KEY_ID="$minio_key" AWS_SECRET_ACCESS_KEY="$minio_secret" AWS_DEFAULT_REGION=us-east-1 no_proxy='*' NO_PROXY='*' \
      aws --endpoint-url "$LOCAL_MINIO" s3 sync "s3://$LOCAL_BUCKET/$prefix/" "$WORK/files/$prefix/" --only-show-errors
    log "Uploading to s3://$dest_bucket/$prefix/ (Yandex Object Storage)"
    AWS_ACCESS_KEY_ID="$sa_key" AWS_SECRET_ACCESS_KEY="$sa_secret" AWS_DEFAULT_REGION="$REGION" \
      aws --endpoint-url "$S3_ENDPOINT" s3 sync "$WORK/files/$prefix/" "s3://$dest_bucket/$prefix/" --only-show-errors
  done
  do_verify_files "$sa_key" "$sa_secret" "$dest_bucket" "$minio_key" "$minio_secret"
}

do_verify_files() {
  local sa_key="$1" sa_secret="$2" dest_bucket="$3" minio_key="$4" minio_secret="$5" ok=1
  for prefix in presets products; do
    local l r
    l="$(AWS_ACCESS_KEY_ID="$minio_key" AWS_SECRET_ACCESS_KEY="$minio_secret" AWS_DEFAULT_REGION=us-east-1 no_proxy='*' NO_PROXY='*' aws --endpoint-url "$LOCAL_MINIO" s3 ls "s3://$LOCAL_BUCKET/$prefix/" --recursive --summarize | tail -2 | tr -d ' \n')"
    r="$(AWS_ACCESS_KEY_ID="$sa_key" AWS_SECRET_ACCESS_KEY="$sa_secret" AWS_DEFAULT_REGION="$REGION" aws --endpoint-url "$S3_ENDPOINT" s3 ls "s3://$dest_bucket/$prefix/" --recursive --summarize | tail -2 | tr -d ' \n')"
    if [ "$l" = "$r" ]; then log "files $prefix/: identical ($l)"; else warn "files $prefix/: local [$l] vs cloud [$r]"; ok=0; fi
  done
  [ "$ok" = 1 ] || return 1
}

do_verify() {
  local ok=1
  for t in "${PRESET_TABLES[@]}"; do
    l="$(local_sum "$LOCAL_PG" "$t")"; r="$(cloud_sum "$t")"
    if [ "$l" = "$r" ]; then log "table $t: identical (${l#* } rows)"; else warn "table $t: local [$l] vs cloud [$r]"; ok=0; fi
  done
  log "product: cloud has $(cloud_sum product | awk '{print $2}') rows (compare with the catalog source)"
  [ "$ok" = 1 ]
}

case "${1:-}" in
  --db) shift; do_db "$@"; do_verify || true ;;
  --files) do_files ;;
  --verify) do_verify ;;
  *) die "usage: migrate-data.sh --db [--products-from CONTAINER] | --files | --verify" ;;
esac
