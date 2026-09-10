#!/usr/bin/env bash
set -euo pipefail

base_url="${1:-https://oreum.devfor.link}"
oreum_id="44e5bef2-cd38-a65e-7eec-5a7b15c07b63"

wait_for_json_marker() {
  local url="$1" marker="$2" response attempt
  for attempt in 1 2 3 4 5 6; do
    response="$(curl --silent --show-error --fail "$url" || true)"
    if [[ "$response" == *"$marker"* ]]; then
      printf '%s' "$response"
      return 0
    fi
    sleep 5
  done
  printf 'Timed out waiting for JSON marker %s from %s\n' "$marker" "$url" >&2
  return 1
}

health="$(wait_for_json_marker "$base_url/actuator/health" '"status":"UP"')"

oreums="$(curl --silent --show-error --fail "$base_url/api/v1/oreums?size=2")"
[[ "$oreums" == *'"totalItems":100'* ]]
[[ "$oreums" == *'"synthetic":true'* ]]

challenge="$(curl --silent --show-error --fail \
  -X POST \
  -H 'X-Demo-User: starter' \
  "$base_url/api/v1/oreums/$oreum_id/location-challenges")"
nonce="$(printf '%s' "$challenge" | sed -n 's/.*"nonce":"\([^"]*\)".*/\1/p')"
[[ -n "$nonce" ]]

measured_at="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
request_id="smoke-$(date +%s%N)"
payload="{\"nonce\":\"$nonce\",\"latitude\":33.250000,\"longitude\":126.250000,\"accuracyMeters\":10,\"measuredAt\":\"$measured_at\"}"

decision="$(curl --silent --show-error --fail \
  -X POST \
  -H 'Content-Type: application/json' \
  -H 'X-Demo-User: starter' \
  -H "Idempotency-Key: $request_id" \
  --data "$payload" \
  "$base_url/api/v1/location-decisions")"
[[ "$decision" == *'"verdict":"QUALIFIED"'* ]]
[[ "$decision" != *'latitude'* ]]
[[ "$decision" != *'longitude'* ]]

retry="$(curl --silent --show-error --fail \
  -X POST \
  -H 'Content-Type: application/json' \
  -H 'X-Demo-User: starter' \
  -H "Idempotency-Key: $request_id" \
  --data "$payload" \
  "$base_url/api/v1/location-decisions")"
[[ "$retry" == "$decision" ]]

printf 'health=UP oreums=100 verdict=QUALIFIED idempotent=true raw_coordinates_returned=false\n'
