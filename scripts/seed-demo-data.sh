#!/usr/bin/env bash
# Seeds the local demo database with the synthetic catalog (catalog/products.csv).
# Presets come from Liquibase (v001 ships three synthetic demo presets), so this only loads products.
#
# Prereq: the demo stack is up (`docker compose up -d` from the repo root).
# Idempotent: re-running does not duplicate rows (ON CONFLICT on product_id).
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CSV="$ROOT/catalog/products.csv"
PG_CONTAINER="${PG_CONTAINER:-designgen-postgres}"
PG_USER="${POSTGRES_USER:-design}"
PG_DB="${POSTGRES_DB:-design_gen}"

if ! docker ps --format '{{.Names}}' | grep -qx "$PG_CONTAINER"; then
  echo "Postgres container '$PG_CONTAINER' is not running. Start the stack first: docker compose up -d" >&2
  exit 1
fi

echo "Seeding synthetic products from $CSV ..."
docker exec -i "$PG_CONTAINER" psql -U "$PG_USER" -d "$PG_DB" -v ON_ERROR_STOP=1 <<SQL
CREATE TEMP TABLE tmp_product (LIKE designgen.product INCLUDING DEFAULTS);
SQL

docker exec -i "$PG_CONTAINER" psql -U "$PG_USER" -d "$PG_DB" -v ON_ERROR_STOP=1 \
  -c "\copy tmp_product (product_id,name,description,category,style,color,material,price,image_url,purchase_url,relevance_score,popularity,in_stock) FROM STDIN WITH (FORMAT csv, HEADER true)" < "$CSV"

docker exec -i "$PG_CONTAINER" psql -U "$PG_USER" -d "$PG_DB" -v ON_ERROR_STOP=1 <<'SQL'
INSERT INTO designgen.product
  (product_id,name,description,category,style,color,material,price,image_url,purchase_url,relevance_score,popularity,in_stock)
SELECT product_id,name,description,category,style,color,material,price,image_url,purchase_url,relevance_score,popularity,in_stock
  FROM tmp_product
ON CONFLICT (product_id) DO NOTHING;
DROP TABLE tmp_product;
SELECT count(*) AS products FROM designgen.product;
SQL
echo "Done."
