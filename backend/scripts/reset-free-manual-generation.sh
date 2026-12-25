#!/bin/bash
# scripts/reset-free-manual-generation.sh
#
# Resets the one-per-account free (0 CR) manual generation entitlement, so a
# test account can claim it again without registering a fresh user each time.
# Clears app_user.free_manual_generation_claimed_at back to NULL directly in
# Postgres (the same effect as an operator rejecting the task, minus needing
# an AWAITING_OPERATOR task to reject).
#
# Usage:
#   ./scripts/reset-free-manual-generation.sh                # defaults to test-user-1
#   ./scripts/reset-free-manual-generation.sh <user_id>       # any other user_id

set -euo pipefail

USER_ID="${1:-test-user-1}"

echo "Resetting free manual generation entitlement for user_id=${USER_ID}..."

docker exec designgen-postgres psql -U design -d design_gen -c \
  "UPDATE designgen.app_user SET free_manual_generation_claimed_at = NULL WHERE user_id = '${USER_ID}' RETURNING user_id, username, free_manual_generation_claimed_at;"

if [[ "$USER_ID" == "test-user-1" ]]; then
  # The mock-security instance (SECURITY_ENABLED=false, port 8080) always answers as
  # test-user-1, so this check is only meaningful for that user_id.
  echo ""
  echo "Verifying via GET /api/v1/design/generate-free-manual/eligibility (mock instance, port 8080)..."
  curl -sf --noproxy '*' http://127.0.0.1:8080/api/v1/design/generate-free-manual/eligibility && echo "" \
    || echo "(could not reach designgen-api on port 8080 - skip if it's not running)"
fi
