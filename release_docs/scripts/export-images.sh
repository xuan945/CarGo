#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
ssh_target=${1:-${CARGO_BACKUP_SSH_TARGET:-}}
[[ -n "$ssh_target" && "$ssh_target" != -* ]] || { echo '请传入 SSH 主机名或设置 CARGO_BACKUP_SSH_TARGET。' >&2; exit 2; }
umask 077
mkdir -p private
archive=private/cargo-images-linux-amd64.tar.gz
partial=$(mktemp "$archive.XXXXXX")
trap 'rm -f -- "$partial"' EXIT
# Use the remote Docker CLI's binary stream, with no TTY or PowerShell text conversion.
ssh -T -o BatchMode=yes -o ConnectTimeout=10 "$ssh_target" 'docker save cargo/auth-service:uat cargo/organization-service:uat cargo/permission-service:uat cargo/vehicle-service:uat cargo/lead-service:uat cargo/auction-service:uat cargo/flash-sale-service:uat cargo/agent-service:uat nginx:1.27-alpine mysql:8.4 redis:7.4-alpine rabbitmq:4.1-management-alpine neo4j:5-community minio/minio:latest elasticsearch:7.17.10 qdrant/qdrant:latest' | gzip -1 > "$partial"
tar -tzf "$partial" | awk '$0 == "manifest.json" { found=1 } END { exit !found }'
mv -- "$partial" "$archive"
