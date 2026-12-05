#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
url=${1:-http://127.0.0.1:$(awk -F= '$1=="CARGO_HTTP_PORT" {print $2;found=1} END {if (!found) print "8080"}' .env)}
wait_ready() {
  local path=$1 pattern=$2 result
  for ((attempt=1; attempt<=40; attempt++)); do
    result=$(curl -fsS --max-time 5 "${url%/}$path" 2>/dev/null) || result=
    if [[ "$result" == *"$pattern"* ]]; then
      printf 'OK %s\n' "$path"
      return 0
    fi
    sleep 2
  done
  printf '健康检查失败 %s\n' "$path" >&2
  docker compose ps >&2
  return 1
}
wait_ready /healthz ok
wait_ready /health/auth UP
wait_ready /health/permission UP
wait_ready /health/agent status
wait_ready / '<div id="app"'
wait_ready '/api/v1/vehicles?page=1&pageSize=1' SUCCESS
