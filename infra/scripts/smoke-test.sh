#!/usr/bin/env bash
# End-to-end smoke test against a running stack.
#
#   1. submits a transaction and waits for it to settle
#   2. fires a burst to trip the velocity detector
#   3. replays a transaction and checks it is re-decided
set -euo pipefail

GATEWAY="${GATEWAY:-http://localhost:8080}"

submit() { # userId amount location -> transactionId
  curl -sS -X POST "$GATEWAY/api/v1/transactions" \
    -H 'Content-Type: application/json' \
    -d "{\"userId\":\"$1\",\"amount\":$2,\"location\":\"$3\"}" |
    sed -n 's/.*"transactionId":"\([^"]*\)".*/\1/p'
}

await_status() { # transactionId -> prints final status
  local id="$1" status="" attempt=0
  while [ $attempt -lt 30 ]; do
    status=$(curl -sS "$GATEWAY/api/v1/transactions/$id" |
      sed -n 's/.*"status":"\([^"]*\)".*/\1/p')
    case "$status" in
      APPROVED|REJECTED) echo "$status"; return 0 ;;
    esac
    attempt=$((attempt + 1))
    sleep 1
  done
  echo "TIMED_OUT (last seen: ${status:-none})"
  return 1
}

echo "==> 1. Low-risk transaction should be APPROVED"
id=$(submit "smoke-user-$RANDOM" 100 India)
echo "    submitted $id -> $(await_status "$id")"

echo "==> 2. Burst of 6 transactions should trip VELOCITY_BREACH"
burst_user="burst-user-$RANDOM"
for _ in 1 2 3 4 5 6; do submit "$burst_user" 50 India >/dev/null; done
last=$(submit "$burst_user" 50 India)
echo "    last of burst $last -> $(await_status "$last")"
curl -sS "$GATEWAY/api/v1/transactions/$last"; echo

echo "==> 3. Replay the first transaction"
curl -sS -X POST "$GATEWAY/api/v1/replay/$id"; echo
echo "    after replay -> $(await_status "$id")"

echo "==> Smoke test complete"
