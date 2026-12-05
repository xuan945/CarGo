# CarGo 汽车零售与经销协作平台

CarGo 把经销后台与消费者门户连在一起。经销商在后台组织成员、授权和发布车源。买家在门户找车、询价、预约、竞拍、抢购，也可以在登录后使用 AI 助手查询本站在售车辆。

- [部署与数据恢复](#部署与数据恢复)
- [功能与使用入口](#功能与使用入口)
- [三条端到端业务流程](#三条端到端业务流程)
- [运行与排障](#运行与排障)

## 部署与数据恢复

### 选择部署方式

| 方式 | 需要什么 | 启动后获得什么 |
| --- | --- | --- |
| 恢复当前环境 | 源码、镜像归档、经授权取得的数据归档 | 快照时点的账号、租户、权限、库存、线索及其他 CarGo 数据 |
| 从完整源码初始化 | 含本次发布的 Agent、Java 构建文件与初始化 SQL 的源码，网络可下载 Maven、npm、PyPI 依赖和 Docker 镜像 | 独立的开发环境、平台管理员及平台总览，可按下文流程从零录入业务 |

准备 Docker Engine 或 Docker Desktop、Compose v2、Node.js 22 LTS、Bash、OpenSSL、curl 和 tar。Windows 使用 WSL2 的 Linux 容器，把仓库放在 WSL 文件系统下再执行。镜像包是 `linux/amd64`，Intel/AMD 主机可直接运行，ARM 主机需要 Docker 的 amd64 模拟支持。建议将至少 8 GB 内存和 15 GB 磁盘空间分配给 Docker。若 Elasticsearch 提示 `vm.max_map_count` 过小，按容器日志调整运行 Docker 的 Linux 内核参数。

源码保留 `back-end/`、`front-end/`、`agent-end/` 和 `release_docs/` 的相对位置。下面所有命令从仓库根目录开始，先执行 `cd release_docs`。在 GitHub 上直接链接本 README 即可保留图片路径。若将正文移到仓库根目录，需要给文档内的 `images/` 等相对链接加上 `release_docs/` 前缀。

### 方式 A：导入服务器快照

通过授权渠道取得 `private/` 下的 `cargo-images-linux-amd64.tar.gz`、`cargo-data-20261205.tar.gz` 和 `SHA256SUMS`，文件名保持一致。镜像和数据是分开的，可在同版本环境复用已加载的镜像。快照含账号哈希、业务记录、队列及恢复所需的基础设施凭据，仅供授权的恢复环境使用。`private/` 已被 Git 忽略，GitHub README、截图与部署脚本可以单独提交。

```bash
cd release_docs
(cd private && shasum -a 256 -c SHA256SUMS) # Linux 也可以用 sha256sum -c SHA256SUMS
gzip -dc private/cargo-images-linux-amd64.tar.gz | docker load
mkdir -p private/snapshot
tar -xzf private/cargo-data-20261205.tar.gz -C private/snapshot
bash scripts/init-env.sh snapshot
bash scripts/build.sh
bash scripts/restore.sh snapshot
```

访问 [CarGo 门户](http://127.0.0.1:8080/) 和 [经销后台](http://127.0.0.1:8080/login)。用快照中已有的管理员账号登录，登录口令由数据所有者提供。顶部租户下拉框可在平台总览和账号已加入的普通租户之间切换。导入的是历史快照，活动的开始和结束时间不会自动改期。要演示进行中的活动，可以通过后台新建一场再发布。

归档采集于 2026-12-05，恢复脚本对空目录执行首次初始化，不会覆盖已存在的运行目录。脚本先还原文件，再启动存储容器与导入 MySQL，最后启动业务服务和 Nginx。每次恢复请使用独立环境。各存储分别采样，快照不构成跨服务事务。首次恢复后重新登录，新的 JWT 签名密钥会使旧环境的登录令牌失效。

### 方式 B：从源码部署演示环境

此路径需要和镜像包对应的应用源码版本。开始前检查 `agent-end/Dockerfile.server`、`back-end/Dockerfile.service`、`back-end/deploy/sql/platform-permission-baseline.sql` 与 `back-end/deploy/sql/bootstrap-platform-admin.sql` 是否齐全。若只取得文档更新，请用方式 A 和与本版本配套的前端源码。方式 B 还需要 `htpasswd`，Debian/Ubuntu 可安装 `apache2-utils`。

```bash
cd release_docs
bash scripts/init-env.sh fresh
bash scripts/build.sh --images
bash scripts/restore.sh fresh
```

`restore.sh fresh` 会要求为演示账号 `admin` 设置新密码。用该账号访问 [经销后台](http://127.0.0.1:8080/login)。这个环境初始只有开发所需的表结构、平台管理员和平台总览。首次发布前，用 [流程一](#流程一平台超级管理员开通租户并建立权限模型) 开通普通租户和建立权限目录，然后依次完成流程二、三。门户首页可直接打开，首次发布车源以后，新车展厅和二手车源才会列出相应内容。保留网关默认的回环地址，本机演示账号由你自行管理。

### 数据归档和 Langfuse 的范围

| 组件 | 归档范围及恢复方式 |
| --- | --- |
| MySQL 8.4 | 独立 `cargo` 库的逻辑备份，含账号、组织、RBAC、ABAC 和业务记录。导入到新 MySQL `cargo` 库 |
| Redis | RDB 快照，在容器首次启动前恢复到数据目录 |
| RabbitMQ | 持久化节点数据及单独导出的队列定义。恢复时保留原节点名和目录，节点数据随卷恢复，定义可用于排障 |
| Neo4j、MinIO | CarGo 独立容器的数据挂载，通过 Windows 卷影复制采集，按崩溃恢复一致性处理。Neo4j 历史日志不参与导入 |
| Agent | SQLite 在线备份，保留现存会话与知识库记录。当源端检查点库非空时一并导出 |
| Qdrant、Elasticsearch | 源端为其他项目共享服务。盘点时 Qdrant 无 CarGo 集合，Elasticsearch 的 CarGo 索引返回 404。新环境启动独立实例，Agent 按需写入 CarGo 集合与索引 |
| Langfuse | `cargo-langfuse` 是独立 Compose 项目，只为 Agent 提供可选追踪。其 Web、Worker、PostgreSQL、ClickHouse、Redis、MinIO 及所有追踪数据均排除 |

### 配置地址和密钥

默认部署通过同一 Nginx 服务提供静态前端、`/api/v1` 和拍卖 WebSocket `/ws/auctions/`。`.env` 是部署参数，`compose.yaml` 中的 `mysql`、`redis`、`rabbitmq` 等是 Compose 内部 DNS 名称。

| 配置位置 | 如何设置 |
| --- | --- |
| `release_docs/.env` | `CARGO_HTTP_PORT` 默认 `8080`。默认绑定 `127.0.0.1`。部署到专用服务器时，可改成允许访问的服务器接口地址并配置防火墙与 HTTPS。数据库、缓存和消息队列保持在容器网络内 |
| Java 服务 `src/main/resources/application.yml` | Docker 用 `compose.yaml` 中的数据库和服务地址覆盖代码默认值。IDE 本地启动时，配置 `CARGO_DB_URL`（认证、组织），以及权限、车辆、线索、拍卖、秒杀各自的 `CARGO_<服务>_DB_URL`。同时设置 DB 用户与密码、`CARGO_REDIS_*`、`RABBITMQ_*` 和服务间令牌 |
| `front-end/.env.development` 或 `.env.development.local` | `VITE_API_BASE_URL=/api/v1`、`VITE_AGENT_BASE_URL=/api/v1`、`VITE_WS_BASE_URL=/ws`、`VITE_MOCK_DOMAINS=`。需覆盖开发代理时，设置 `VITE_LOCAL_AUTH_URL`、`VITE_LOCAL_ORGANIZATION_URL`、`VITE_LOCAL_PERMISSION_URL`、`VITE_LOCAL_VEHICLE_URL`、`VITE_LOCAL_LEAD_URL`、`VITE_LOCAL_AUCTION_URL`、`VITE_LOCAL_FLASH_SALE_URL`、`VITE_LOCAL_AGENT_URL`。变量对应 `vite.config.js` |
| 平台管理员 ID | 默认 `1`。修改部署的 `CARGO_PLATFORM_SUPER_ADMIN_USER_IDS` 时，用相同的 ID 列表设置 `VITE_PLATFORM_SUPER_ADMIN_USER_IDS` 后重新构建前端。这个设置须与已有数据库账号对应 |
| Agent 配置 | 在 `release_docs/.env` 填 `DASHSCOPE_API_KEY`，必要时设置模型、兼容 API 地址和 `CARGO_AGENT_RERANK_URL`。Java 和 Agent 必须使用相同的 JWT 密钥及签发者。语义索引默认采用 `qwen3.7-text-embedding-flash`、1024 维，变更后重建相关向量索引。联网降级默认关闭 |
| 可选 Langfuse | 使用独立部署或云服务时填 `LANGFUSE_BASE_URL`、`LANGFUSE_PUBLIC_KEY`、`LANGFUSE_SECRET_KEY`。从 Agent 容器访问宿主机时，需要使用容器可访问的地址。留空可启动 CarGo，Agent 只是不上传追踪 |

修改容器运行参数后在 `release_docs` 执行 `docker compose up -d`。修改前端变量后执行 `bash scripts/build.sh` 并刷新页面。快照中的 RabbitMQ 节点名与数据目录关联，恢复时沿用生成的配置。

### 本地前后端开发启动

部署恢复成功后，可以保留 Docker 后端，用本地 Vue 做联调。在 `front-end` 下执行：

```bash
npm ci
export VITE_MOCK_DOMAINS=''
export VITE_LOCAL_AUTH_URL=http://127.0.0.1:8080
export VITE_LOCAL_ORGANIZATION_URL=$VITE_LOCAL_AUTH_URL
export VITE_LOCAL_PERMISSION_URL=$VITE_LOCAL_AUTH_URL
export VITE_LOCAL_VEHICLE_URL=$VITE_LOCAL_AUTH_URL
export VITE_LOCAL_LEAD_URL=$VITE_LOCAL_AUTH_URL
export VITE_LOCAL_AUCTION_URL=$VITE_LOCAL_AUTH_URL
export VITE_LOCAL_FLASH_SALE_URL=$VITE_LOCAL_AUTH_URL
export VITE_LOCAL_AGENT_URL=$VITE_LOCAL_AUTH_URL
npm run dev
```

打开 [Vite 开发页](http://localhost:5173/)，Vite 将 API 和 WebSocket 转发给 Docker 网关。改用 IDE 跑后端时，从 `release_docs` 执行：

```bash
docker compose stop gateway auth organization permission vehicle lead auction flash-sale agent
docker compose -f compose.yaml -f compose.dev-ports.yaml up -d mysql redis rabbitmq neo4j qdrant elasticsearch
```

在 IDE 的运行配置中把数据库地址设为 `jdbc:mysql://127.0.0.1:13306/cargo?serverTimezone=Asia/Shanghai`，数据库账号为 `cargo`。Redis 指向 `127.0.0.1:16379`，RabbitMQ 指向 `127.0.0.1:15673`。认证与内部服务令牌使用 `.env` 中对应的值，与 `compose.yaml` 里的变量映射保持一致。使用 JDK 17，在 `back-end` 运行 `mvn -DskipTests package`，再运行各模块主类或打包好的 JAR。默认端口依次是认证 `8201`、组织 `8202`、权限 `8203`、车辆 `8204`、线索 `8205`、拍卖 `8206`、秒杀 `8207`。使用 Vite 默认代理时，移除上面的 `VITE_LOCAL_*_URL` 覆盖。

Python Agent 本地开发在 `agent-end` 使用 Python 3.11，创建虚拟环境、`pip install -e .`，参考 `.env.example` 设置 Java 服务地址、Qdrant、Elasticsearch 和 DashScope。运行 `uvicorn app.main:app --host 127.0.0.1 --port 8210`，然后在门户用买家账号登录打开助手。需要维护组织和业务数据时，使用应用界面或其 API。

## 功能与使用入口

### 组织成员系统

| 当前上下文 | 用户身份 | 能做什么 |
| --- | --- | --- |
| 平台总览 | 平台超级管理员 | 在「租户与用户」创建平台账号、选择首个管理员并开通普通租户。在「业务建模器」维护平台权限目录。可进入有权限的组织与成员页面 |
| 普通租户 | 租户超级管理员 | 在本租户维护组织、成员、角色和权限策略。可在相应组织下处理 B 端业务。权限配置器也可由切换到普通租户的平台注册超级管理员进入 |
| 普通租户 | 店长、销售、评估师、拍卖人员等内部用户 | 按实际授予的角色进入业务模块。组织和 ABAC 数据范围决定能看到哪些记录及字段。角色名称本身不保证有某项权限 |
| 门户 | 游客或买家 | 游客浏览公开内容。买家通过独立的买家登录参与竞价或抢购、使用 AI 助手。买家账号不属于某个经销组织 |

「租户与用户」分为**创建用户**和**创建租户**两个页签。先创建准备担任首个管理员的启用账号，再在创建租户页面搜索并选择该账号。成功后系统创建根组织，将首个管理员加入根节点并绑定租户超级管理员角色。普通用户可在创建时选择所属租户，也可暂不分配。

「组织与成员」分为**组织结构**和**成员管理**。组织结构维护集团、区域、子公司、门店等组织节点，在具体节点挂载人员。成员管理用于把平台已有账号加入当前租户。成员先加入租户再挂载到组织，每人在同一租户内归属一个组织。顶部租户切换改变租户上下文，组织选择改变本次操作的组织范围。[组织与成员截图](release_docs/images/organization.png)

### B 端业务功能

下表入口均在**普通租户**的后台，需要相应的读权限，按钮还受具体操作权限和记录状态约束。

| 页面 | 做什么 | C 端效果 |
| --- | --- | --- |
| [新车管理](release_docs/images/dealer-new.png) | 在新车业务组织下录入品牌、车型、配置、价格等信息，编辑草稿、发布或下架 | 发布后的记录进入新车展厅，可在详情页发起询价或预约 |
| [二手车管理](release_docs/images/dealer-used.png) | 在二手车业务组织下录入车源和车况，维护检测报告，发布或下架 | 发布后的记录进入二手车源，也可作为拍卖标的 |
| [线索管理](release_docs/images/dealer-lead.png) | 接收询价、试驾和到店请求，按组织、状态等筛选，分配跟进人并记录跟进与结果 | 买家的表单或经确认的 Agent 请求流入车源归属组织 |
| [拍卖管理](release_docs/images/dealer-auction.png) | 从已发布的二手车创建拍卖草稿，设定竞价时间、起拍价和加价规则。有发布权限的用户可以发布，再按状态撤下或确认成交 | 拍卖大厅显示已排期、进行中或已结束的拍卖。竞拍室展示实时报价和出价记录 |
| [新车秒杀管理](release_docs/images/dealer-flash.png) | 从已发布新车创建活动，配置固定价、库存、开始和结束时间。发布后可跟踪订单，按状态下架 | 门户展示限时活动，买家在活动窗口内抢购，同一账号每场限购一单 |

### 权限配置器

业务建模器由平台定义**系统里有哪些资源、动作、实体字段和可用条件**。权限配置器在普通租户内把其中的能力分配给**角色、用户和组织**。访问业务时，先由 RBAC 决定能否执行某个动作，再由启用 ABAC 的资源按规则限定可见的数据行与字段。

| 页面 | 配置内容 |
| --- | --- |
| [角色绑定](release_docs/images/permission-roles.png) | 按姓名、组织、角色找成员。「配置角色」管理租户角色并查看平台角色模板。编辑成员时给其组织成员关系绑定角色，角色可在成员范围内生效 |
| [RBAC 权限策略](release_docs/images/permission-rbac.png) | 选择角色，添加由平台资源目录开放的「资源 × 动作」，例如 `vehicle:read` 和 `vehicle:publish`。按需授予查看、创建、编辑、发布等动作 |
| [ABAC 权限包](release_docs/images/permission-abac.png) | 配置行级组织范围和用户归属，以及列级条件。行级可分别针对上级、本级、下级选择不允许、允许全部或仅归属本人。列级可结合受信网络、时间段、设备与浏览器。权限包绑定到用户或组织，用户绑定优先于组织绑定 |
| [敏感字段配置](release_docs/images/permission-sensitive.png) | 从平台开放字段选择本租户的脱敏方式，设置不脱敏、部分脱敏或完全脱敏。此处维护本租户的当前字段配置，与权限包的环境条件共同决定返回结果 |

### 业务建模器

入口位于**平台总览 → 业务建模器**。只有平台超级管理员可以管理这些页面。代码中的实际资源和动作编码须与目录一致，新增目录项之后仍需租户分配权限。

| 页面 | 配置内容 |
| --- | --- |
| [平台角色模板](release_docs/images/modeler-roles.png) | 管理平台级角色模板、编码、适用组织层级及启停状态，供租户绑定时选择 |
| [动作类型](release_docs/images/modeler-actions.png) | 管理 `READ`、`CREATE`、`PUBLISH` 等标准动作编码、名称和状态 |
| [资源类型](release_docs/images/modeler-resources.png) | 登记 `vehicle`、`pre_owned_vehicle`、`sales_lead`、`auction`、`flash_sale`、`organization` 等资源，关联所属服务、允许的动作及是否启用 ABAC |
| [ABAC 实体字段](release_docs/images/modeler-entities.png) | 扫描、保存表结构快照。登记表对应的实体、主键、租户和组织字段、候选用户归属字段、行列策略开放范围与默认脱敏方式 |
| [ABAC 父子实体](release_docs/images/modeler-relations.png) | 声明父表字段与子表字段的关联，例如 `pre_owned_vehicle.id → auction.pre_owned_vehicle_id`。当子实体没有本身适用的行规则时，可继承父表的数据范围。只有业务服务已接入的范围规则才会影响查询 |
| [ABAC 控制组件](release_docs/images/modeler-capabilities.png) | 设定租户可以使用的行级组织范围组件以及列级条件组件。这里开放组件，实际包与绑定在租户内配置 |

### C 端业务功能

- **车辆展厅**支持浏览已发布的新车和二手车。详情页查看配置、报价或车况，从对应车源进入询价预约表单提交信息。[新车展厅](release_docs/images/portal-new.png) · [二手车源](release_docs/images/portal-used.png)
- **拍卖大厅**按状态筛选活动，在竞拍室查看价格和记录。出价需要买家登录，卖方组织成员不能竞拍自己组织的标的。[拍卖大厅](release_docs/images/portal-auction.png)
- **新车秒杀**显示固定价、剩余量和活动时间。以活动开始时间、库存和当前账号的下单状态判定是否能抢购。[新车秒杀](release_docs/images/portal-flash.png)
- **AI 助手**由登录后的买家在右侧打开，可创建和切换多个会话。Agent 处理普通聊天、汽车知识咨询和本站在售咨询。知识咨询使用独立向量集合和关键词索引。试驾或到店请求在用户确认后通过 Java 服务创建线索。RAG 文件上传及管理 API 仅允许平台超级管理员身份调用。

平台超级管理员可用 `POST /api/v1/agent/admin/rag/documents` 上传文件，`GET` 同一路径列出已上传文档，`DELETE /api/v1/agent/admin/rag/documents/{id}` 删除。将 `CARGO_ADMIN_TOKEN` 设置为本次平台登录取得的访问令牌后，可在本地测试上传：

```bash
curl --fail-with-body http://127.0.0.1:8080/api/v1/agent/admin/rag/documents \
  -H "Authorization: Bearer $CARGO_ADMIN_TOKEN" \
  -F 'file=@vehicle-guide.md'
```

## 三条端到端业务流程

截图取自当前页面。后台账号、成员及业务表格内容已按需遮盖，页面标题、操作和组织层级入口仍可对照。

### 流程一：平台超级管理员开通租户并建立权限模型

1. 以平台超级管理员登录，切到**平台总览 → 业务建模器**。登记角色模板、系统已有的动作和资源，并关联资源与动作。首次使用至少配置组织和计划演示的业务资源。建议在开通租户前完成这一步，租户初始管理员会按开通时的资源动作目录取得权限。按需扫描实体字段、保存快照、配置父子关系并启用所需 ABAC 组件。
2. 到**租户与用户 → 创建用户**，建一个启用的演示管理员账号，暂不分配租户。
3. 到**创建租户**，填写唯一的租户编码及名称，用「搜索用户」选中刚建的账号，点击「开通租户」。预期结果是租户进入 `ACTIVE`，首个管理员在根组织有租户超管角色。
4. 切换到新建的普通租户，在「组织与成员」创建门店等节点。通过「成员管理」加入先前创建的业务用户，再到组织结构挂载对应节点。

从空库演示时可以先建一间新车门店和一个销售账号。将 `organization` 关联 `READ`、`CREATE`、`UPDATE`，将 `vehicle` 关联 `READ`、`CREATE`、`UPDATE`、`PUBLISH`、`UNPUBLISH`。第一轮演示可先关闭 `vehicle` 的 ABAC，再在流程二配置实体及权限包、开启 ABAC，验证组织范围的差异。其他资源可以按相同方式逐步添加。

![平台总览中创建租户并选择首个租户管理员](release_docs/images/platform-tenants.png)

![业务建模器中的资源类型与资源动作入口](release_docs/images/modeler-resources.png)

### 流程二：租户管理员配置租户内权限

1. 用首个租户管理员账号登录新租户。检查示例销售已加入**当前租户**并挂载在新车门店。
2. 到**权限配置器 → 角色绑定 → 配置角色**创建租户角色或选用合适模板。在成员列表编辑该销售，为其组织成员关系绑定角色。
3. 到**RBAC 权限策略**选择该角色，只授予需要的资源动作。例如授予新车查看、录入，批准发布的动作单独授予店长。若选择不到动作，回平台业务建模器确认「资源类型」中已关联并启用它。
4. 对开启 ABAC 的资源配置对应的**ABAC 权限包**，例如仅本店或仅本人，并绑定到组织或用户。在**敏感字段配置**选择演示字段的脱敏方式。用该销售账号重新登录，确认可访问获授权模块，并对比另一个组织的记录和敏感字段显示。

![为租户成员绑定角色](release_docs/images/permission-roles.png)

![按角色配置资源动作的 RBAC 策略](release_docs/images/permission-rbac.png)

### 流程三：从 B 端上架到 C 端展示与转化

1. 在普通租户选定经销组织，以有资源操作权限的销售录入新车及二手车草稿。请使用虚构车辆和联系方式。切换到有发布权限的管理员或店长审核信息并发布。
2. 打开门户的**新车展厅**或**二手车源**，通过品牌或车型找到刚发布的车，查看详情。点击「询价预约」，选择试驾或到店，填写演示联系方式并提交。回到同组织的**线索管理**，核对来源车辆，分配跟进人并提交跟进记录。[线索管理截图](release_docs/images/dealer-lead.png)
3. 用已发布的二手车建立拍卖，将开始时间设在几分钟之后，发布后到门户拍卖大厅查找。用独立买家账号在时间窗口内进入竞拍室出价。结束后查看后台结算并确认或拒绝结果。[后台拍卖截图](release_docs/images/dealer-auction.png) · [门户拍卖截图](release_docs/images/portal-auction.png)
4. 用已发布的新车建立秒杀，设置活动窗口、限量库存和固定价。发布后用买家账号在**新车秒杀**和活动窗口内试下单，回后台核对活动订单。[后台秒杀截图](release_docs/images/dealer-flash.png) · [门户秒杀截图](release_docs/images/portal-flash.png)
5. 已配置 DashScope 时，可在门户右侧打开 AI 助手，问「本站有哪些已发布的新车？」。再请求预约指定车辆试驾，根据界面提示核对联系方式并确认。预期结果是出现预约受理反馈，并在对应门店的线索管理中查到记录。

![经销后台的新车管理入口与车源操作](release_docs/images/dealer-new.png)

![消费者门户的新车展厅](release_docs/images/portal-new.png)

## 运行与排障

```bash
cd release_docs
bash scripts/smoke.sh                     # 网关、认证、权限、Agent、前端和车辆 API
docker compose ps
docker compose logs --tail 100 permission
docker compose stop                       # 保留 .runtime 与容器，之后可 start
docker compose start
```

- **浏览器能开但 API 返回 502**：看目标容器的日志。确认网关路由的上游端口与 `compose.yaml` 的 `SERVER_PORT` 对应。项目根页面应经本发布包网关访问，旧服务器 Nginx 的根路径可能只提供 API 或返回 404。
- **登录提示尚未分配租户**：先在平台总览开通租户或将账号加入已有租户，重新登录后选择普通租户。加入租户后还要在组织结构挂载成员，并按需绑定角色。
- **页面没有数据显示**：确认当前租户、组织、角色权限和 ABAC 包，检查车源是否已发布，拍卖或秒杀是否在正确活动时段。
- **权限服务启动时报 JDBC 超时**：先从 Docker 网络检查 `mysql:3306`，再核对 `CARGO_PERMISSION_DB_URL`。本地 IDE 需要可达的宿主机端口，Docker 容器内应使用服务名。
- **RabbitMQ 导入后队列为空**：核对恢复用的 `CARGO_RABBITMQ_HOSTNAME`、挂载目录中的节点名和容器日志。先保留已导入的目录供检查，避免重新初始化现有实例。
- **AI 服务有健康响应但回答失败**：核对 DashScope 密钥、模型名称及账号可用权限，然后查看 Agent 日志。RAG 效果需要先通过管理员接口导入知识，并保证 Qdrant 和 Elasticsearch 可写。
- **Docker 查询也失败**：先用 SSH 核对宿主机磁盘与 Docker 引擎状态。Windows 上优先恢复 Docker Desktop 和 WSL 后端，然后检查容器健康以及 MySQL、Redis、RabbitMQ 的实际端口映射。

发布脚本位于 [`scripts/`](release_docs/scripts/)。快照导出使用 [`export-data.ps1`](release_docs/scripts/export-data.ps1)，镜像归档使用 [`export-images.sh`](release_docs/scripts/export-images.sh)，浏览器截图可用 [`capture-guide.mjs`](release_docs/scripts/capture-guide.mjs) 重新采集。快照归档和脚本的检查记录见 [发布清单](release_docs/MANIFEST.md)。
