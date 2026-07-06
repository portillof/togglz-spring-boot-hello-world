#!/usr/bin/env bash
#
# Fires requests at the demo app and summarises how often HELLO_WORLD was ON.
#
#   ./test.sh              -> 1 request  (see the raw response)
#   ./test.sh 100          -> 100 anonymous requests (each gets a random user)
#                             + ON/OFF summary — perfect for the gradual rollout demo
#   ./test.sh 10 alice     -> 10 requests as the same user "alice"
#                             (gradual rollout is sticky: always the same verdict)
#
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
COUNT="${1:-1}"
USER_NAME="${2:-}"

on=0
off=0

for _ in $(seq 1 "$COUNT"); do
  if [[ -n "$USER_NAME" ]]; then
    response=$(curl -sf "$BASE_URL/hello?user=$USER_NAME")
  else
    response=$(curl -sf "$BASE_URL/hello")
  fi
  echo "$response"
  if [[ "$response" == *"HELLO_WORLD=ON"* ]]; then
    on=$((on + 1))
  else
    off=$((off + 1))
  fi
done

if [[ "$COUNT" -gt 1 ]]; then
  echo "----------------------------------------------"
  echo "Total: $COUNT   ON: $on   OFF: $off   (~$((on * 100 / COUNT))% ON)"
fi
