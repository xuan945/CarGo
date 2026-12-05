#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077
if [[ -e .env ]]; then
  echo '已有 .env，保留现有配置。'
  exit 0
fi
mode=${1:-fresh}
if [[ "$mode" != fresh && "$mode" != snapshot ]]; then
  echo '用法: bash scripts/init-env.sh [fresh|snapshot]' >&2
  exit 2
fi
if [[ "$mode" == snapshot && ! -s private/snapshot/snapshot.env ]]; then
  echo '请先解压私有快照，使 private/snapshot/snapshot.env 存在。' >&2
  exit 2
fi
{
  for name in MYSQL_ROOT_PASSWORD MYSQL_PASSWORD REDIS_PASSWORD CARGO_AUTH_JWT_SECRET CARGO_INTERNAL_TOKEN; do
    printf '%s=%s\n' "$name" "$(openssl rand -hex 32)"
  done
  if [[ "$mode" == snapshot ]]; then
    cat private/snapshot/snapshot.env
  else
    for name in RABBITMQ_DEFAULT_PASS NEO4J_PASSWORD MINIO_ROOT_PASSWORD; do
      printf '%s=%s\n' "$name" "$(openssl rand -hex 24)"
    done
  fi
  printf '%s\n' 'CARGO_HTTP_PORT=8080' 'CARGO_HTTP_BIND=127.0.0.1' 'CARGO_PLATFORM_SUPER_ADMIN_USER_IDS=1' 'DASHSCOPE_API_KEY=' 'LANGFUSE_PUBLIC_KEY=' 'LANGFUSE_SECRET_KEY='
} > .env
printf '已创建 .env（%s）。\n' "$mode"
