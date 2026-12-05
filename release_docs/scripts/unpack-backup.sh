#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077

key=${1:-private/cargo-backup-key.pem}
test -s "$key" || { echo '用法: bash scripts/unpack-backup.sh <获授权的私钥文件>' >&2; exit 2; }
if [[ -e private/snapshot || -e frontend-dist ]]; then
  echo '快照目录或前端目录已存在。请使用新的仓库副本解包。' >&2
  exit 2
fi
(
  cd backup
  if command -v sha256sum >/dev/null; then sha256sum -c SHA256SUMS; else shasum -a 256 -c SHA256SUMS; fi
)
mkdir -p private
stage=$(mktemp -d "$PWD/private/unpack.XXXXXX")
trap 'rm -f -- "$stage/bundle.tar.gz" "$stage/cargo-data-20261205.tar.gz" "$stage/frontend-dist.tar.gz"; rmdir -- "$stage"' EXIT

# Verify the authenticated envelope before extracting any members.
openssl cms -decrypt -binary -inform DER -in backup/cargo-server-20261205.tar.gz.cms \
  -inkey "$key" -out "$stage/bundle.tar.gz"
tar -xzf "$stage/bundle.tar.gz" -C "$stage" cargo-data-20261205.tar.gz frontend-dist.tar.gz
mkdir -p private/snapshot frontend-dist
tar -xzf "$stage/cargo-data-20261205.tar.gz" -C private/snapshot
tar -xzf "$stage/frontend-dist.tar.gz" -C frontend-dist
chmod -R a+rX frontend-dist
test -s private/snapshot/cargo.sql && test -s frontend-dist/index.html
printf '已解包服务器快照与配套前端。\n'
