#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077

destination=config/local.env
if [[ -e "$destination" ]]; then
  printf '%s 已存在，保留现有配置。\n' "$destination"
  exit 0
fi
command -v openssl >/dev/null || { echo '请先安装 OpenSSL。' >&2; exit 2; }
stage=$(mktemp "config/.local-env.XXXXXX")
trap 'rm -f -- "$stage"' EXIT
while IFS= read -r line || [[ -n "$line" ]]; do
  if [[ "$line" == *=GENERATE ]]; then
    printf '%s=%s\n' "${line%=GENERATE}" "$(openssl rand -hex 32)"
  else
    printf '%s\n' "$line"
  fi
done < config/local.env.example > "$stage"
ln "$stage" "$destination"
printf '已生成 %s。第三方 API 密钥初始为空。\n' "$destination"
