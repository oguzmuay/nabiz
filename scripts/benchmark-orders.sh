#!/bin/sh
set -eu

base_url="${NABIZ_BASE_URL:-http://localhost:8080}"
customer_id="${NABIZ_CUSTOMER_ID:-100001}"
credentials="${NABIZ_CREDENTIALS:-admin:1234}"
warmups="${NABIZ_BENCH_WARMUPS:-20}"
samples="${NABIZ_BENCH_SAMPLES:-200}"
result_file="$(mktemp -t nabiz-f3-p95.XXXXXX)"
trap 'rm -f "$result_file"' EXIT

request() {
  curl --fail --silent --show-error --output /dev/null \
    --user "$credentials" \
    --write-out '%{time_total}\n' \
    "$base_url/orders?customerId=$customer_id"
}

i=0
while [ "$i" -lt "$warmups" ]; do
  request >/dev/null
  i=$((i + 1))
done

i=0
while [ "$i" -lt "$samples" ]; do
  request >>"$result_file"
  i=$((i + 1))
done

p95_seconds="$(sort -n "$result_file" | awk -v n="$samples" 'NR == int((n * 95 + 99) / 100) { print; exit }')"
p95_ms="$(awk -v seconds="$p95_seconds" 'BEGIN { printf "%.3f", seconds * 1000 }')"

echo "F3 customerId=$customer_id samples=$samples p95=${p95_ms}ms"
awk -v p95="$p95_ms" 'BEGIN { exit !(p95 < 200) }'
