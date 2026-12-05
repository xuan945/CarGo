#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077

archive=private/cargo-data-20261205.tar.gz
output=backup/cargo-server-20261205.tar.gz.cms
certificate=private/cargo-backup-public.pem
key=private/cargo-backup-key.pem
test -s "$archive" && test -s frontend-dist/index.html
[[ ! -e "$output" && ! -e backup/SHA256SUMS ]] || { echo '备份已封装。请为下一份快照使用新文件名。' >&2; exit 2; }
mkdir -p backup
if [[ ! -e "$key" && ! -e "$certificate" ]]; then
  openssl req -x509 -newkey rsa:3072 -noenc -days 3650 \
    -subj '/CN=CarGo Backup' -keyout "$key" -out "$certificate"
fi
test -s "$key" && test -s "$certificate"
stage=$(mktemp -d "$PWD/private/seal.XXXXXX")
trap 'rm -f -- "$stage/cargo-data-20261205.tar.gz" "$stage/frontend-dist.tar.gz" "$stage/backup.cms"; rmdir -- "$stage"' EXIT
cp "$archive" "$stage/cargo-data-20261205.tar.gz"
COPYFILE_DISABLE=1 tar -czf "$stage/frontend-dist.tar.gz" -C frontend-dist .
COPYFILE_DISABLE=1 tar -czf - -C "$stage" cargo-data-20261205.tar.gz frontend-dist.tar.gz |
  openssl cms -encrypt -binary -aes-256-gcm -outform DER -out "$stage/backup.cms" "$certificate"
openssl cms -decrypt -binary -inform DER -in "$stage/backup.cms" -inkey "$key" |
  tar -xOzf - cargo-data-20261205.tar.gz | cmp - "$archive"
mv -- "$stage/backup.cms" "$output"
chmod 644 "$output"
(cd backup && shasum -a 256 "${output#backup/}") > backup/SHA256SUMS
chmod 644 backup/SHA256SUMS
printf '已封装 %s。解密私钥保存在 %s。\n' "$output" "$key"
