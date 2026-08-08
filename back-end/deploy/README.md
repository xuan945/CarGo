# CarGo 验收环境部署

## 当前可启动范围

默认验收栈启动 Nginx、认证服务、权限服务、MySQL、Redis、RabbitMQ 和 Neo4j。Nginx 将 `/api/v1/auth/` 转发到认证服务，并将 `/api/v1/modeler/` 转发到权限服务；业务建模器依赖权限服务提供已发布目录和元数据扫描能力。MinIO 仍为可选 Profile；车辆、线索和拍卖服务应在相应业务服务纳入编排后再开放路由。RabbitMQ 管理界面仅在 Docker 私有网络开放，不映射宿主机端口。

## 服务器准备

建议 Ubuntu 24.04、16 vCPU、64 GB RAM、1 TB NVMe。使用 Docker 官方 apt 仓库安装 Docker Engine 与 Compose plugin；只在云安全组和主机防火墙中开放 TCP 80（上线改为 443）。不要对公网暴露 MySQL、Redis、Neo4j 或 MinIO。

## Windows 远端服务器

本编排的 MySQL、Redis、Nginx、Neo4j、MinIO 和 Java 服务均为 **Linux 容器**。因此 Windows 主机上的 Docker 必须运行在 Linux containers 模式；不要切换为 Windows containers。

- 如果远端主机是 Windows 10/11，使用 Docker Desktop 的 WSL 2 或 Hyper-V Linux backend，并确认 `docker info` 输出 `OSType: linux`。
- 如果远端主机是 Windows Server，不使用 Docker Desktop；由运维提供受支持的 Linux-container Docker 运行时/虚拟机。Docker 官方不支持在 Windows Server 上运行 Docker Desktop。
- 将仓库放在本地 NTFS 磁盘，例如 `D:\CarGo`，不要放在网络共享盘、OneDrive 同步目录或包含中文/空格的路径。
- 验收环境将 MySQL、Redis、Neo4j、MinIO 与 RabbitMQ 标准端口映射到 Windows 宿主机，供研发人员通过 ZeroTier 远程诊断。必须只允许 ZeroTier 网段 `172.26.0.0/16` 入站，严禁向公网、安全组或任意来源开放这些端口。

```powershell
New-NetFirewallRule -DisplayName 'CarGo UAT HTTP' -Direction Inbound -Action Allow -Protocol TCP -LocalPort 80
New-NetFirewallRule -DisplayName 'CarGo UAT Data via ZeroTier' -Direction Inbound -Action Allow -Protocol TCP -LocalPort 3306,6379,7474,7687,9000,9001,5672,15672 -RemoteAddress 172.26.0.0/16
docker info --format '{{.OSType}}'
```

映射端口：MySQL `3306`、Redis `6379`、Neo4j HTTP/Bolt `7474/7687`、MinIO API/Console `9000/9001`、RabbitMQ AMQP/Management `5672/15672`。访问前须使用 ZeroTier 地址；密码、账号沿用 `deploy/.env.uat`，不要把它们写入客户端连接串、截图或仓库。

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
