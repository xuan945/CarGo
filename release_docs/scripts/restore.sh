#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

test -s .env || { echo '请先执行 init-env.sh。' >&2; exit 2; }
test -s frontend-dist/index.html || { echo '请先执行 unpack-backup.sh。' >&2; exit 2; }
existing_containers=$(docker compose ps -aq)
if [[ -e .runtime || -n "$existing_containers" ]]; then
  echo '发现已有运行目录或本项目容器。请在独立的新目录和新的 Compose 项目名下恢复。' >&2
  exit 2
fi
seed=private/snapshot
for file in cargo.sql dump.rdb cargo-agent.db snapshot.env bind-mounts.tar.gz; do
  test -s "$seed/$file" || { echo "快照缺少 $file" >&2; exit 2; }
done
images=$(docker compose config --images)
while IFS= read -r image; do
  docker image inspect "$image" >/dev/null || { echo "请先加载发布镜像缺少的 $image" >&2; exit 2; }
done <<< "$images"

runtime=$PWD/.runtime
umask 077
mkdir -p "$runtime"/{mysql,redis,rabbitmq,neo4j/data,minio,agent,qdrant,elasticsearch}
cp "$seed/dump.rdb" "$runtime/redis/dump.rdb"
cp "$seed/cargo-agent.db" "$runtime/agent/cargo-agent.db"
if [[ -s "$seed/cargo-agent.checkpoints.db" ]]; then
  cp "$seed/cargo-agent.checkpoints.db" "$runtime/agent/cargo-agent.checkpoints.db"
fi
docker run --rm --platform linux/amd64 --entrypoint tar \
  --mount "type=bind,src=$PWD/$seed,dst=/snapshot,readonly" \
  --mount "type=bind,src=$runtime,dst=/restore" \
  mysql:8.4 --numeric-owner -xzf /snapshot/bind-mounts.tar.gz -C /restore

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

docker compose up -d --pull never --wait --wait-timeout 240 mysql redis rabbitmq neo4j minio qdrant elasticsearch
docker compose exec -T mysql sh -ec 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot --default-character-set=utf8mb4 cargo' < "$seed/cargo.sql"

docker compose up -d --pull never
bash scripts/smoke.sh
