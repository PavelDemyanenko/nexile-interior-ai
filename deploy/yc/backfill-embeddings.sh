#!/usr/bin/env bash
# Rebuilds the catalog embeddings in the cloud (POST /api/v1/products/backfill-embeddings) through OpenRouter -
# needed after product names/descriptions change (the vectors are built from name/category/style/color/material/
# description). Costs a few cents. The endpoint needs an ADMIN account (give the role once:
# ./grant-role.sh you@example.com ADMIN). Credentials are asked interactively (nothing is stored or printed):
#   ENV=test ./backfill-embeddings.sh
. "$(dirname "$0")/lib.sh"
need curl python3
HOST="$(state_get public_host)"; [ -n "$HOST" ] || die "no public_host in $STATE_FILE"
BASE="https://$HOST/api/v1"
read -r -p "Admin e-mail: " EMAIL
read -r -s -p "Password: " PASSWORD; echo
PROXYLESS=(env -u http_proxy -u https_proxy -u HTTP_PROXY -u HTTPS_PROXY)
BODY="$(EMAIL="$EMAIL" PASSWORD="$PASSWORD" python3 -c 'import json,os;print(json.dumps({"email":os.environ["EMAIL"],"password":os.environ["PASSWORD"]}))')"
TOKEN="$("${PROXYLESS[@]}" curl -s -m 30 -X POST "$BASE/auth/login" -H 'Content-Type: application/json' -d "$BODY" \
  | python3 -c 'import sys,json;print(json.load(sys.stdin).get("accessToken",""))' 2>/dev/null)"
unset PASSWORD BODY
[ -n "$TOKEN" ] || die "login failed (wrong credentials?)"
log "Rebuilding embeddings in the cloud (about 20-60 s)..."
"${PROXYLESS[@]}" curl -s -m 600 -X POST "$BASE/products/backfill-embeddings" -H "Authorization: Bearer $TOKEN" -w '\nHTTP %{http_code}\n'
echo "expected: {\"indexed\":387,\"failed\":0,\"total\":387} and HTTP 200 (403 = the account has no ADMIN role)"
