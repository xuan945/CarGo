# 本地开发中间件与私有配置

从 GitHub 拉取源码后，可启动独立的本地中间件供开发联调。完整项目部署及业务数据恢复继续使用 [服务器备份恢复指南](../release_docs/README.md)。

## 1. 生成私有配置

准备 Bash、OpenSSL 和 Docker Compose v2。Windows 用户在启用 Docker Desktop 集成的 WSL2 中执行。以下命令从仓库根目录运行：

```bash
bash scripts/init-local-config.sh
```

脚本根据 `config/local.env.example` 生成被 Git 忽略的 `config/local.env`，随机创建数据库、缓存、消息队列、JWT 和服务间调用的凭据。重复执行会保留已有配置。接入你自己的中间件时，把真实地址和凭据填入该文件。服务器使用独立的 `back-end/deploy/.env.uat`（参考同目录 `.env.uat.example`）。

## 2. 启动中间件

```bash
docker compose --env-file config/local.env -f back-end/deploy/compose.local.yaml up -d --wait
docker compose --env-file config/local.env -f back-end/deploy/compose.local.yaml ps
```

| 组件 | 默认本机地址 | 本地配置项 |
| --- | --- | --- |
| MySQL | `127.0.0.1:13306` | `CARGO_DB_HOST`、`CARGO_DB_PORT`、`CARGO_DB_NAME`、`CARGO_DB_USERNAME`、`CARGO_DB_PASSWORD`。容器首次初始化另需 `MYSQL_ROOT_PASSWORD` |
| Redis | `127.0.0.1:16379` | `CARGO_REDIS_HOST`、`CARGO_REDIS_PORT`、`CARGO_REDIS_USERNAME`、`CARGO_REDIS_PASSWORD` |
| RabbitMQ | `127.0.0.1:15673`，管理页 `http://127.0.0.1:25673` | `RABBITMQ_HOST`、`RABBITMQ_PORT`、`RABBITMQ_DEFAULT_USER`、`RABBITMQ_DEFAULT_PASS`。`CARGO_RABBITMQ_*` 引用同组变量 |
| Qdrant、Elasticsearch | `http://127.0.0.1:6333`、`http://127.0.0.1:9200` | `QDRANT_URL`、`QDRANT_API_KEY`、`ELASTICSEARCH_URL`。接入需要认证的 Elasticsearch 时设置 `ELASTICSEARCH_USERNAME`、`ELASTICSEARCH_PASSWORD`，本地容器留空 |
| Neo4j | `bolt://127.0.0.1:17687` | `CARGO_NEO4J_URI`、`CARGO_NEO4J_USERNAME`、`CARGO_NEO4J_PASSWORD` |
| MinIO | API `http://127.0.0.1:19000`，控制台 `http://127.0.0.1:19001` | `MINIO_API_PORT`、`MINIO_CONSOLE_PORT`、`MINIO_ROOT_USER`、`MINIO_ROOT_PASSWORD` |

默认启动 MySQL、Redis、RabbitMQ。AI 检索联调启用 `ai`，需要 Neo4j 或 MinIO 时启用 `extra`：

```bash
docker compose --env-file config/local.env -f back-end/deploy/compose.local.yaml --profile ai up -d --wait
docker compose --env-file config/local.env -f back-end/deploy/compose.local.yaml --profile extra up -d --wait
```

容器使用独立命名卷，`stop` 保留数据。若端口被占用，修改配置中的对应端口。MySQL 和 RabbitMQ 的初始化密码只在首次创建数据卷时生效，复用已有卷时使用其当前凭据。

## 3. 让前后端读取配置

Java 使用 Spring 环境变量，下面以认证服务为例。使用真实业务接口前，先恢复项目所需的表结构和数据。`scripts/with-local-env.sh` 会在启动进程前注入本地配置。使用 IDE 时，在运行配置中加载同一份环境变量文件，或将需要的配置项填入环境变量栏。若个别模块需要连接不同的库，用 `CARGO_PERMISSION_DB_URL` 等模块级 JDBC 地址覆盖公共数据库参数。

```bash
mvn -f back-end/pom.xml -DskipTests package
bash scripts/with-local-env.sh java -jar back-end/cargo-auth-service/target/cargo-auth-service-0.1.0-SNAPSHOT.jar
```

Java 七个服务默认使用 `8201` 至 `8207`。Agent 默认使用 `8210`。两端必须读取同一个至少 32 字节的 `CARGO_AUTH_JWT_SECRET`。需要 AI 请求时，将 `DASHSCOPE_API_KEY`、可选的 `DASHSCOPE_BASE_URL` 和 `CARGO_AGENT_RERANK_URL` 填入私有文件。Langfuse 单独部署，只在需要追踪时填写 `LANGFUSE_BASE_URL`、`LANGFUSE_PUBLIC_KEY`、`LANGFUSE_SECRET_KEY`。联网降级默认关闭。

```bash
cd agent-end
python3 -m venv .venv
.venv/bin/pip install -e .
bash ../scripts/with-local-env.sh .venv/bin/uvicorn app.main:app --host 127.0.0.1 --port 8210
```

前端在 `front-end` 下执行 `npm ci` 和 `npm run dev`，访问 `http://localhost:5173`。Vite 默认通过同源 `/api/v1` 代理到本机 Java 与 Agent。代理目标需要变化时，在 Git 忽略的 `front-end/.env.development.local` 中设置 `VITE_LOCAL_*_URL`，例如 `VITE_LOCAL_PERMISSION_URL=http://127.0.0.1:8203`。`VITE_*` 仅用于公开路径或地址，密钥存放于服务端配置。

权限服务的 `CARGO_PERMISSION_TRUSTED_NETWORK_CIDRS` 支持以逗号分隔的 IPv4/IPv6 网段。为空时所有请求均视为非可信网段。部署代理应覆盖用户自行提交的转发头，只将受控网段配置为可信网络。曾写入 Git 历史的密码或密钥需要在相应服务上另行轮换。
