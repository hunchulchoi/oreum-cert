#!/usr/bin/env bash
set -euo pipefail

base_url="${1:-https://oreum.devfor.link}"
requests="${2:-10}"
concurrency="${3:-10}"
target_ms="${4:-500}"

if ! [[ "$requests" =~ ^[1-9][0-9]*$ && "$concurrency" =~ ^[1-9][0-9]*$ && "$target_ms" =~ ^[1-9][0-9]*$ ]]; then
  printf 'usage: %s [base_url] [requests] [concurrency] [target_ms]\n' "$0" >&2
  exit 2
fi

result_dir="$(mktemp -d)"
trap 'rm -rf "$result_dir"' EXIT

oreums="$(curl --silent --show-error --fail "$base_url/api/v1/oreums?size=2")"
[[ "$oreums" == *'"totalItems":100'* ]]
[[ "$oreums" == *'"synthetic":true'* ]]

export base_url result_dir
seq "$requests" | xargs -r -P "$concurrency" -I '{}' sh -c '
  curl --silent --show-error --fail --output /dev/null --write-out "%{time_total}\n" \
    "$base_url/api/v1/oreums?query=%EC%98%A4%EB%A6%84&size=20" > "$result_dir/{}.seconds"
'

rank=$(( (requests * 95 + 99) / 100 ))
p95_seconds="$(sort -n "$result_dir"/*.seconds | sed -n "${rank}p")"
[[ -n "$p95_seconds" ]]
p95_ms="$(awk -v seconds="$p95_seconds" 'BEGIN { printf "%.0f", seconds * 1000 }')"

if ! awk -v actual="$p95_ms" -v target="$target_ms" 'BEGIN { exit !(actual <= target) }'; then
  printf 'search_requests=%s concurrency=%s p95_ms=%s target_ms=%s status=FAIL\n' \
    "$requests" "$concurrency" "$p95_ms" "$target_ms" >&2
  exit 1
fi

printf 'search_requests=%s concurrency=%s p95_ms=%s target_ms=%s status=PASS\n' \
  "$requests" "$concurrency" "$p95_ms" "$target_ms"
