# 发布清单

本次从 2026-12-05（北京时间）的 CarGo 部署采集。`compose.yaml` 为独立恢复环境编排，使用本目录的 Nginx 配置和从仓库源码生成的前端产物。日常使用步骤见 [CarGo README](README.md)。

| 文件 | 内容 |
| --- | --- |
| `private/cargo-images-linux-amd64.tar.gz` | 约 1.8 GiB，16 个 Linux amd64 镜像。包括 7 个 CarGo Java 服务、Python Agent、Nginx、MySQL、Redis、RabbitMQ、Neo4j、MinIO、Elasticsearch 和独立版 Qdrant |
| `backup/cargo-server-20261205.tar.gz.cms` | 约 921 KiB，纳入 Git。使用 OpenSSL CMS 和 AES-256-GCM 加密，包含原始数据归档与配套前端产物 |
| `backup/SHA256SUMS`、`backup/IMAGES.SHA256` | 加密数据备份、配套 Docker 镜像的 SHA-256 校验文件 |
| `private/cargo-backup-key.pem` | 单独交付的解密私钥，供有权限的部署者使用 |
| `compose.yaml`、`nginx.conf` | 恢复所需的网络、服务、持久化挂载、Vue 路由回退及 API/WS 代理 |
| `compose.dev-ports.yaml` | IDE 联调用的回环地址端口映射 |
| `images/` | 21 张实际页面截图，覆盖平台、普通租户权限与业务页以及消费者门户 |

`cargo.sql` 含 57 张表，以 MySQL 单事务导出。Redis 使用 RDB 复制快照，Agent 使用 SQLite 在线备份，检查点文件当时为空。RabbitMQ、Neo4j 和 MinIO 的本地挂载来自 Windows VSS，带有原始持久化数据。RabbitMQ 的 JSON 定义是补充备份，原节点名保存在私有配置中。此归档未包含共享服务的其他项目数据、Neo4j 历史日志、Langfuse 数据或模型与追踪服务密钥。

已完成的验证包括归档的 SHA-256 校验、加密备份解密后和原始数据归档逐字节匹配、镜像 tar 的 16 个标签检查、数据 tar 成员检查、MySQL dump 完整结束标记、SQLite `integrity_check`、Redis RDB 导出成功、前端生产构建、Compose 配置解析、脚本语法、README 图片引用及 Git 忽略规则。截图通过现有界面和 API 采集。已清理服务器上的临时数据导出副本。

恢复包的独立容器启动测试受到源服务器故障影响。Docker API 在验证阶段返回 500，未完成新的整栈启动验收、Nginx 容器内配置检查及独立 MySQL 恢复测试。恢复脚本会在部署机运行 `smoke.sh`，确认网关、认证、权限、Agent、前端及车辆 API。验证脚本 `scripts/verify-package.ps1` 可在 Windows Docker 主机上用临时容器单独检查 Nginx 配置及 SQL 导入。
