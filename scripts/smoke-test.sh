#!/usr/bin/env bash
# Phase 12 — end-to-end smoke test (24 assertions).
# Usage:
#   BASE_URL=http://localhost:8081 ./scripts/smoke-test.sh   # docker-compose (nginx)
#   BASE_URL=http://localhost:8080 ./scripts/smoke-test.sh   # local Spring Boot
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8081}"
PY="${PYTHON:-$(command -v python3 || command -v python || true)}"
if [ -z "$PY" ]; then
    echo "ERROR: python3 or python is required to parse JSON responses." >&2
    exit 1
fi

pass=0
fail=0

log() { printf '\n\033[1;36m▸ %s\033[0m\n' "$*"; }
ok()  { printf '  \033[32m✔\033[0m %s\n' "$1"; pass=$((pass + 1)); }
bad() { printf '  \033[31m✘\033[0m %s\n' "$1"; fail=$((fail + 1)); }

require() {
    local expected=$1 got=$2 label=$3
    if [ "$got" = "$expected" ]; then
        ok "$label ($expected)"
    else
        bad "$label (want $expected, got $got)"
    fi
}

http() {
    # http METHOD path [token] [body] [idem_key]
    local method=$1 path=$2 token=${3:-} body=${4:-} idem_key=${5:-}
    local args=(-s -o /dev/null -w '%{http_code}' -X "$method" "$BASE_URL$path")
    [ -n "$token" ]    && args+=(-H "Authorization: Bearer $token")
    [ -n "$idem_key" ] && args+=(-H "Idempotency-Key: $idem_key")
    [ -n "$body" ]     && args+=(-H 'Content-Type: application/json' -d "$body")
    curl "${args[@]}"
}

json() {
    # json METHOD path [token] [body] [idem_key] -> prints raw response body
    local method=$1 path=$2 token=${3:-} body=${4:-} idem_key=${5:-}
    local args=(-s -X "$method" "$BASE_URL$path")
    [ -n "$token" ]    && args+=(-H "Authorization: Bearer $token")
    [ -n "$idem_key" ] && args+=(-H "Idempotency-Key: $idem_key")
    [ -n "$body" ]     && args+=(-H 'Content-Type: application/json' -d "$body")
    curl "${args[@]}"
}

json_field() {
    local key=$1
    "$PY" -c "import sys, json; data = json.load(sys.stdin); print(data.get('$key', ''))"
}

login() {
    local email=$1 pw=$2
    json POST /api/v1/auth/login "" "{\"email\":\"$email\",\"password\":\"$pw\"}" | json_field token
}

# ═══════════════════════════════════════════════════════════════════════

log "1. Health"
require 200 "$(http GET /api/health)" "/api/health public"

log "2. Auth required"
require 401 "$(http GET /api/v1/accounts)" "no auth -> 401"
require 401 "$(http GET /api/v1/accounts not-a-jwt)" "bad token -> 401"

log "3. Seed users login"
ADMIN=$(login admin@bank.local admin123)
TELLER=$(login teller@bank.local teller123)
CUST=$(login alice@mail.com alice123)
[ -n "$ADMIN" ]  && ok "admin login"    || bad "admin login"
[ -n "$TELLER" ] && ok "teller login"   || bad "teller login"
[ -n "$CUST" ]   && ok "customer login" || bad "customer login"

log "4. RBAC matrix"
require 200 "$(http GET /api/v1/accounts "$CUST")" "customer read accounts"
require 403 "$(http POST /api/v1/transactions/deposit "$CUST" '{"accountNumber":"x","amount":1}')" "customer deposit denied"
require 403 "$(http DELETE /api/v1/accounts/x "$CUST")" "customer delete denied"
require 403 "$(http GET /api/v1/reports/totals-by-type "$CUST")" "customer reports denied"
require 403 "$(http DELETE /api/v1/accounts/x "$TELLER")" "teller delete denied"
require 200 "$(http GET /api/v1/reports/totals-by-type "$TELLER")" "teller reports allowed"

log "5. Full account lifecycle"
CID="SMOKE-$(date +%s)"
ACC=$(json POST /api/v1/accounts "$TELLER" \
    "{\"customer\":{\"id\":\"$CID\",\"name\":\"Smoke Test\",\"email\":\"$CID@test.local\"},\"accountType\":\"SAVINGS\",\"initialDeposit\":5000}" \
    | json_field accountNumber)
[ -n "$ACC" ] && ok "created $ACC" || bad "create account"
require 200 "$(http GET "/api/v1/accounts/$ACC" "$ADMIN")" "read created account"
require 200 "$(http POST /api/v1/transactions/deposit "$TELLER" "{\"accountNumber\":\"$ACC\",\"amount\":500}")" "deposit 500"
require 422 "$(http POST /api/v1/transactions/withdraw "$TELLER" "{\"accountNumber\":\"$ACC\",\"amount\":5000}")" "withdraw below min -> 422"
require 400 "$(http POST /api/v1/transactions/deposit "$TELLER" "{\"accountNumber\":\"$ACC\",\"amount\":-1}")" "negative amount -> 400"
require 400 "$(http DELETE "/api/v1/accounts/$ACC" "$ADMIN")" "delete non-zero -> 400"

log "6. Transfer idempotency"
CID2="${CID}-B"
ACC2=$(json POST /api/v1/accounts "$TELLER" \
    "{\"customer\":{\"id\":\"$CID2\",\"name\":\"Smoke B\",\"email\":\"$CID2@test.local\"},\"accountType\":\"SAVINGS\",\"initialDeposit\":3000}" \
    | json_field accountNumber)
KEY="smoke-idem-$(date +%s)"
BODY="{\"fromAccount\":\"$ACC\",\"toAccount\":\"$ACC2\",\"amount\":200}"
require 200 "$(http POST /api/v1/transactions/transfer "$CUST" "$BODY" "$KEY")" "first transfer"
require 200 "$(http POST /api/v1/transactions/transfer "$CUST" "$BODY" "$KEY")" "retry with same key"
BAL=$(json GET "/api/v1/accounts/$ACC" "$ADMIN" | json_field balance)
if "$PY" -c "import sys; sys.exit(0 if abs(float('$BAL') - 5300.0) < 0.01 else 1)" 2>/dev/null; then
    ok "balance after idempotent retry = 5300.0"
else
    bad "balance = $BAL (expected 5300.0)"
fi

log "7. Frontend"
require 200 "$(http GET /index.html)" "SPA index.html served"
require 200 "$(http GET /styles/tokens.css)" "tokens.css served"
require 200 "$(http GET /api/bankApi.js)" "bankApi.js served"

# ═══════════════════════════════════════════════════════════════════════
echo
echo "════════════════════════════════════════════"
printf "  PASS: %d   FAIL: %d\n" "$pass" "$fail"
echo "════════════════════════════════════════════"
[ "$fail" -eq 0 ] || exit 1
