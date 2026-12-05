# CarGo 验收环境部署

## 当前可启动范围

默认验收栈启动 Nginx、认证服务、权限服务、MySQL、Redis、RabbitMQ 和 Neo4j。Nginx 将 `/api/v1/auth/` 转发到认证服务，并将 `/api/v1/modeler/` 转发到权限服务；业务建模器依赖权限服务提供已发布目录和元数据扫描能力。MinIO 仍为可选 Profile；车辆、线索和拍卖服务应在相应业务服务纳入编排后再开放路由。RabbitMQ 管理界面映射到 Cargo 专用宿主机端口，仅允许 ZeroTier 网段访问。

## 服务器准备

本机源码开发请使用 [本地中间件与私有配置指南](../../docs/LOCAL-ENVIRONMENT.md)。服务器部署参数请保存在 `.env.uat`。

建议 Ubuntu 24.04、16 vCPU、64 GB RAM、1 TB NVMe。使用 Docker 官方 apt 仓库安装 Docker Engine 与 Compose plugin；只在云安全组和主机防火墙中开放 TCP 80（上线改为 443）。不要对公网暴露 MySQL、Redis、Neo4j 或 MinIO。

## Windows 远端服务器

本编排的 MySQL、Redis、Nginx、Neo4j、MinIO 和 Java 服务均为 **Linux 容器**。因此 Windows 主机上的 Docker 必须运行在 Linux containers 模式；不要切换为 Windows containers。

- 如果远端主机是 Windows 10/11，使用 Docker Desktop 的 WSL 2 或 Hyper-V Linux backend，并确认 `docker info` 输出 `OSType: linux`。
- 如果远端主机是 Windows Server，不使用 Docker Desktop；由运维提供受支持的 Linux-container Docker 运行时/虚拟机。Docker 官方不支持在 Windows Server 上运行 Docker Desktop。
- 将仓库放在本地 NTFS 磁盘，例如 `D:\CarGo`，不要放在网络共享盘、OneDrive 同步目录或包含中文/空格的路径。
- 独立验收栈将 MySQL、Redis、Neo4j、MinIO 与 RabbitMQ 映射到 Cargo 专用宿主机端口，供研发人员通过 ZeroTier 远程诊断。必须只允许 ZeroTier 网段 （由部署者配置的 CIDR） 入站，严禁向公网、安全组或任意来源开放这些端口。启动前用 `Get-NetTCPConnection -State Listen` 核对宿主机端口没有被其他进程占用。

```powershell
New-NetFirewallRule -DisplayName 'CarGo UAT HTTP' -Direction Inbound -Action Allow -Protocol TCP -LocalPort 80
New-NetFirewallRule -DisplayName 'CarGo UAT Data via ZeroTier' -Direction Inbound -Action Allow -Protocol TCP -LocalPort 13306,16379,15673,25673,17474,17687,19000,19001 -RemoteAddress $env:CARGO_ALLOWED_DEPLOY_CIDR
docker info --format '{{.OSType}}'
```

独立验收栈的宿主机端口：MySQL `13306`、Redis `16379`、RabbitMQ AMQP/Management `15673/25673`、Neo4j HTTP/Bolt `17474/17687`、MinIO API/Console `19000/19001`。这些值可在 `deploy/.env.uat` 中覆盖；容器间仍使用标准端口。`cargo-langfuse` 是独立项目，不属于此编排，也不需要改动。访问前须使用 ZeroTier 地址；密码、账号沿用 `deploy/.env.uat`，不要把它们写入客户端连接串、截图或仓库。本地 Java 服务的直连默认值已经对应上述 Cargo 专用端口；如果使用下文的共享基础设施编排，应通过环境变量覆盖成本机已有基础设施的端口。

Windows PowerShell 启动命令：

```powershell
Set-Location D:\CarGo\back-end
Copy-Item deploy\.env.uat.example deploy\.env.uat
# 编辑 deploy\.env.uat，替换所有 CHANGE_ME 值。
docker compose --env-file deploy\.env.uat -f deploy\compose.uat.yaml config
docker compose --env-file deploy\.env.uat -f deploy\compose.uat.yaml up -d --build
docker compose --env-file deploy\.env.uat -f deploy\compose.uat.yaml ps
Invoke-WebRequest http://localhost/healthz
Invoke-WebRequest http://localhost/actuator/health
```

验收人员从外部访问时使用 `http://<Windows-服务器-IP>/healthz`；若服务器位于云上，还必须在云安全组仅对白名单来源开放 TCP 80。验收完成后，应将入口切换为 TLS 终止的 443，并关闭 80 或仅保留其跳转到 HTTPS。

## 复用服务器已有基础设施

服务器已经运行 MySQL、Redis、RabbitMQ、Neo4j、Qdrant 与 Elasticsearch 时，使用
`compose.server.yaml`。该编排只启动 CarGo 的七个 Java 服务、Python Agent 和 Nginx，
并通过 `.env.uat` 中配置的 `CARGO_SHARED_INFRA_NETWORK` 复用基础设施。

首次部署按以下顺序执行：

在服务器本地环境中设置 `CARGO_DEPLOY_ROOT`（仓库路径）、`CARGO_ALLOWED_DEPLOY_CIDR`（允许接入的网段），使用追踪时另填 `CARGO_LANGFUSE_ROOT`。

```powershell
Set-Location (Join-Path $env:CARGO_DEPLOY_ROOT 'back-end')
$cargoEnvFile = Join-Path $env:CARGO_DEPLOY_ROOT 'back-end\deploy\.env.uat'
Copy-Item deploy\.env.uat.example $cargoEnvFile
# 编辑 $cargoEnvFile，填写本机数据目录、外部网络和各项凭据。

powershell -ExecutionPolicy Bypass -File deploy\prepare-server-env.ps1 `
  -EnvFile $cargoEnvFile
powershell -ExecutionPolicy Bypass -File deploy\prepare-shared-infra.ps1 `
  -EnvFile $cargoEnvFile
powershell -ExecutionPolicy Bypass -File deploy\apply-permission-core-baseline.ps1

docker compose --env-file $cargoEnvFile -f deploy\compose.server.yaml -p cargo up -d --build
```

`prepare-shared-infra.ps1` 只创建 CarGo 自己的数据库与 RabbitMQ 用户，并同步共享
Redis/Neo4j 的认证信息；不会修改其他系统的 schema。权限脚本采用只新增、不删除的
核心基线，避免在未确认历史数据库版本时执行破坏性迁移。

Langfuse 保持独立 Compose 项目。在其容器已经启动后，执行下列脚本可幂等创建
`CarGo Agent` 项目、生成并保存项目 key，再把 key 注入 Agent 环境文件；脚本不会创建
默认登录用户，也不会输出 key：

```powershell
powershell -ExecutionPolicy Bypass -File deploy\configure-langfuse-integration.ps1 `
  -LangfuseRoot $env:CARGO_LANGFUSE_ROOT -CargoEnvPath $cargoEnvFile
Set-Location $env:CARGO_LANGFUSE_ROOT
docker compose up -d --force-recreate langfuse-web
Set-Location (Join-Path $env:CARGO_DEPLOY_ROOT 'back-end')
docker compose --env-file $cargoEnvFile -f deploy\compose.server.yaml -p cargo `
  up -d --force-recreate cargo-agent-service
powershell -ExecutionPolicy Bypass -File deploy\verify-server-stack.ps1 `
  -LangfuseRoot $env:CARGO_LANGFUSE_ROOT -CargoEnvPath $cargoEnvFile
```

若 Docker Hub 在部署网络中不可达，`pull-public-images-with-skopeo.ps1` 会在隔离容器内
通过镜像代理拉取 Langfuse 依赖并导入 Docker；它不会挂载 Docker socket。

若服务器的 Python 包源临时不可用，但现有 Agent 镜像已经包含完整依赖，可只更新应用代码：

```powershell
Set-Location (Join-Path $env:CARGO_DEPLOY_ROOT 'agent-end')
docker build --build-arg CARGO_AGENT_BASE_IMAGE=cargo/agent-service:uat `
  -t cargo/agent-service:uat-next -f Dockerfile.server-overlay .
docker tag cargo/agent-service:uat-next cargo/agent-service:uat
Set-Location '..\back-end'
docker compose --env-file $cargoEnvFile -f deploy\compose.server.yaml -p cargo `
  up -d --no-build --force-recreate cargo-agent-service
```

## 启动

```bash
cd /opt/cargo/back-end
cp deploy/.env.uat.example deploy/.env.uat
chmod 600 deploy/.env.uat
# 编辑 deploy/.env.uat，替换所有 CHANGE_ME 值。
docker compose --env-file deploy/.env.uat -f deploy/compose.uat.yaml config
docker compose --env-file deploy/.env.uat -f deploy/compose.uat.yaml up -d --build
docker compose --env-file deploy/.env.uat -f deploy/compose.uat.yaml ps
curl http://127.0.0.1/healthz
curl http://127.0.0.1/actuator/health
```

启用图谱和对象存储（它们暂时没有业务服务连接）时：

```bash
docker compose --env-file deploy/.env.uat -f deploy/compose.uat.yaml --profile graph --profile storage up -d
```

## 运维与备份

- 查看日志：`docker compose --env-file deploy/.env.uat -f deploy/compose.uat.yaml logs -f cargo-auth-service`。
- 备份 MySQL：通过 `docker compose exec mysql mysqldump` 导出到宿主机受保护目录；备份前验证可恢复性。
- 更新：先在备份环境测试镜像，再执行 `up -d --build`；MySQL、Redis、Neo4j 数据卷不得在未确认目标的情况下删除。
- 生产不使用本文件作为高可用方案：应将 MySQL、Redis、MQ、ES 与 Neo4j 分别升级为集群，并把无状态服务迁移至 Kubernetes。
# 平台超级管理员增量初始化

共享 MySQL 最小基线只创建 `admin` 账号是不够的：当前后台要求有效的租户上下文，
平台页面还要求该租户的 `tenant_type` 为 `PLATFORM_OVERVIEW`。
`seed-development-admin.sql` 只负责账号，不能替代平台初始化。

本次修复脚本为 `bootstrap-platform-admin.ps1`，使用两个同目录 `sql/` 文件：

- `platform-permission-baseline.sql`：补建当前权限模型缺失的表，并幂等增加 `role.scope_level`。
- `bootstrap-platform-admin.sql`：为已存在的有效 `admin`（ID 1）补齐平台总览租户、根组织、
  租户/组织成员关系，以及平台管理员角色绑定和租户管理员角色模板。

使用前确认权限服务的 `CARGO_PERMISSION_PLATFORM_SUPER_ADMIN_USER_IDS` 包含 `1`，
应用确实连接 `mysql-container` 的 `cargo` 库，并暂停其他管理员配置写入。
脚本每次先创建完整数据库备份，再执行增量 SQL；不改密码，不删除业务数据，
也不会把现有普通租户改成平台总览。平台租户和根组织使用实际分配的 ID，不写死为 1。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File deploy\bootstrap-platform-admin.ps1 `
  -SqlDirectory (Join-Path $PWD 'deploy\sql') `
  -BackupDirectory $env:CARGO_BACKUP_DIR
```

适用范围是已核验的共享 MySQL 5.7 最小基线及本脚本完成后的重复执行，
不是任意旧库的通用迁移器。已有旧版 ABAC 数据必须另行审查迁移；
`CREATE TABLE IF NOT EXISTS` 不会升级已有表结构。DDL 不受 MySQL 事务回滚保护，
失败时应保留并核对备份，不能盲目重跑历史迁移。
不要执行 `database/reset_to_platform_overview*.sql` 代替初始化，它们会删除数据。

执行后退出旧登录，再验证登录响应包含 `platformSuperAdmin=true`、
有效默认租户及 `PLATFORM_OVERVIEW` 类型；同时验证平台租户列表、组织上下文、
`/api/v1/modeler/platform-roles`、`/api/v1/modeler/catalog` 和刷新令牌。
