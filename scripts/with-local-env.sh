#!/usr/bin/env bash
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
config=${CARGO_LOCAL_ENV_FILE:-"$root/config/local.env"}
if [[ $# -eq 0 || ! -r "$config" ]]; then
  echo '请先生成 config/local.env，再执行 bash scripts/with-local-env.sh <命令> [参数...]。' >&2
  exit 2
fi
# The local env file is maintained by the developer and uses Bash assignment syntax.
set -a
source "$config"
set +a
exec "$@"
