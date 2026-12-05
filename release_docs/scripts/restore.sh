#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

mode=${1:-}
if [[ "$mode" != fresh && "$mode" != snapshot ]]; then
  echo '用法: bash scripts/restore.sh fresh|snapshot' >&2
  exit 2
fi
test -s .env || { echo '请先执行 init-env.sh。' >&2; exit 2; }
test -s frontend-dist/index.html || { echo '请先执行 build.sh。' >&2; exit 2; }
if [[ -e .runtime || -n "$(docker compose ps -aq)" ]]; then
  echo '发现已有运行目录或本项目容器。请在独立的新目录和新的 Compose 项目名下恢复。' >&2
  exit 2
fi
seed=private/snapshot
if [[ "$mode" == snapshot ]]; then
  for file in cargo.sql dump.rdb cargo-agent.db snapshot.env; do
    test -s "$seed/$file" || { echo "快照缺少 $file" >&2; exit 2; }
  done
else
  for path in ../back-end/deploy/sql/platform-permission-baseline.sql ../back-end/deploy/sql/bootstrap-platform-admin.sql; do
    test -s "$path" || { printf '当前源码版本缺少 %s，请使用对应版本源码或从快照恢复。\n' "$path" >&2; exit 2; }
  done
  command -v htpasswd >/dev/null || { echo '请安装 htpasswd（Debian/Ubuntu 为 apache2-utils）。' >&2; exit 2; }
  read -rs -p '为本机演示环境的 admin 设置新密码（8–72 字节）: ' bootstrap_password
  printf '\n'
  password_bytes=$(printf %s "$bootstrap_password" | wc -c | tr -d ' ')
  if (( password_bytes < 8 || password_bytes > 72 )); then
    echo '密码长度不符合要求。' >&2
    exit 2
  fi
  seed_hash=$(printf '%s\n' "$bootstrap_password" | htpasswd -niBC 12 admin | cut -d: -f2 | tr -d '\r\n')
  unset bootstrap_password
  [[ "$seed_hash" =~ ^\$2[aby]\$[0-9]{2}\$[./A-Za-z0-9]{53}$ ]] || { echo '未能生成 BCrypt 密码哈希。' >&2; exit 2; }
fi

runtime=$PWD/.runtime
umask 077
mkdir -p "$runtime"/{mysql,redis,rabbitmq,neo4j/data,minio,agent,qdrant,elasticsearch}
if [[ "$mode" == snapshot ]]; then
  cp "$seed/dump.rdb" "$runtime/redis/dump.rdb"
  cp "$seed/cargo-agent.db" "$runtime/agent/cargo-agent.db"
  if [[ -s "$seed/cargo-agent.checkpoints.db" ]]; then
    cp "$seed/cargo-agent.checkpoints.db" "$runtime/agent/cargo-agent.checkpoints.db"
  fi
  if [[ -s "$seed/bind-mounts.tar.gz" ]]; then
    docker run --rm --platform linux/amd64 --entrypoint tar \
      --mount "type=bind,src=$PWD/$seed,dst=/snapshot,readonly" \
      --mount "type=bind,src=$runtime,dst=/restore" \
      mysql:8.4 --numeric-owner -xzf /snapshot/bind-mounts.tar.gz -C /restore
  fi
fi

# The server image runs as uid 10001 and Elasticsearch uses uid 1000.
docker run --rm --platform linux/amd64 --entrypoint sh \
  --mount "type=bind,src=$runtime,dst=/restore" mysql:8.4 -ec \
  'chown -R 10001:999 /restore/agent
   chown -R 1000:0 /restore/elasticsearch
   chown -R 999:1000 /restore/redis
   chown -R 100:101 /restore/rabbitmq
   chown -R 7474:7474 /restore/neo4j/data
   if [ -f /restore/rabbitmq/.erlang.cookie ]; then chmod 400 /restore/rabbitmq/.erlang.cookie; fi
   chmod 755 /restore/minio /restore/qdrant'

pull_policy=missing
if [[ "$mode" == snapshot ]]; then pull_policy=never; fi
docker compose up -d --pull "$pull_policy" --wait --wait-timeout 240 mysql redis rabbitmq neo4j minio qdrant elasticsearch
mysql_input() {
  docker compose exec -T mysql sh -ec 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot --default-character-set=utf8mb4 cargo'
}
if [[ "$mode" == snapshot ]]; then
  mysql_input < "$seed/cargo.sql"
  if [[ ! -s "$seed/bind-mounts.tar.gz" && -s "$seed/rabbitmq-definitions.json" ]]; then
    docker compose cp "$seed/rabbitmq-definitions.json" rabbitmq:/tmp/cargo-release-definitions.json
    docker compose exec -T rabbitmq rabbitmqctl import_definitions /tmp/cargo-release-definitions.json
    docker compose exec -T rabbitmq rm /tmp/cargo-release-definitions.json
  fi
else
  for service in auth organization permission vehicle lead auction flash-sale; do
    mysql_input < "../back-end/cargo-$service-service/src/main/resources/schema.sql"
  done
  mysql_input < ../back-end/deploy/sql/platform-permission-baseline.sql
  sed -E "s@'\\\$2[aby]\\\$[0-9]{2}\\\$[./A-Za-z0-9]{53}'@'$seed_hash'@" ../back-end/database/seed-development-admin.sql | mysql_input
  mysql_input < ../back-end/deploy/sql/bootstrap-platform-admin.sql
fi

docker compose up -d --pull "$pull_policy"
bash scripts/smoke.sh
