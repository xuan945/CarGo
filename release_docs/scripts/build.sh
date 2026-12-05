#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
release_dir=$PWD
if [[ "${1:-}" == --images ]]; then
  for path in ../back-end/Dockerfile.service ../agent-end/Dockerfile.server; do
    test -f "$path" || { printf '当前源码版本缺少 %s，请使用对应版本源码或加载发布镜像。\n' "$path" >&2; exit 2; }
  done
  # Image tags match compose.yaml, even when built from source on a new machine.
  for service in auth organization permission vehicle lead auction flash-sale; do
    docker build --platform linux/amd64 -f ../back-end/Dockerfile.service \
      --build-arg "SERVICE=cargo-$service-service" -t "cargo/$service-service:uat" ../back-end
  done
  docker build --platform linux/amd64 -f ../agent-end/Dockerfile.server -t cargo/agent-service:uat ../agent-end
fi
admin_ids=${VITE_PLATFORM_SUPER_ADMIN_USER_IDS:-1}
(
  cd ../front-end
  npm ci
  VITE_API_BASE_URL=/api/v1 VITE_AGENT_BASE_URL=/api/v1 VITE_WS_BASE_URL=/ws \
    VITE_MOCK_DOMAINS= VITE_PLATFORM_SUPER_ADMIN_USER_IDS="$admin_ids" \
    npm run build:uat -- --outDir "$release_dir/frontend-dist" --emptyOutDir
)
