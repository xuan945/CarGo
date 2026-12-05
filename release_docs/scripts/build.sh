#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
release_dir=$PWD
admin_ids=${VITE_PLATFORM_SUPER_ADMIN_USER_IDS:-1}
(
  cd ../front-end
  npm ci
  VITE_API_BASE_URL=/api/v1 VITE_AGENT_BASE_URL=/api/v1 VITE_WS_BASE_URL=/ws \
    VITE_MOCK_DOMAINS= VITE_PLATFORM_SUPER_ADMIN_USER_IDS="$admin_ids" \
    npm run build:uat -- --outDir "$release_dir/frontend-dist" --emptyOutDir
)
