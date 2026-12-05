#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077
if [[ -e .env ]]; then
  echo '已有 .env，保留现有配置。'
  exit 0
fi
if [[ ! -s private/snapshot/snapshot.env ]]; then
  echo '请先执行 unpack-backup.sh，使 private/snapshot/snapshot.env 存在。' >&2
  exit 2
fi
{
  for name in MYSQL_ROOT_PASSWORD MYSQL_PASSWORD REDIS_PASSWORD CARGO_AUTH_JWT_SECRET CARGO_INTERNAL_TOKEN; do
    printf '%s=%s\n' "$name" "$(openssl rand -hex 32)"
  done
  cat private/snapshot/snapshot.env
  printf '%s\n' 'CARGO_HTTP_PORT=8080' 'CARGO_HTTP_BIND=127.0.0.1' 'CARGO_PLATFORM_SUPER_ADMIN_USER_IDS=1' 'DASHSCOPE_API_KEY=' 'LANGFUSE_PUBLIC_KEY=' 'LANGFUSE_SECRET_KEY='
} > .env
printf '已按服务器快照创建 .env。\n'
