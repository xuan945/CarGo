# CarGo 前端开发文档（当前后端基线）

> 【2026-08 权限重构】权限中心、业务建模器和前端鉴权展示将按 [重构计划](11-PERMISSION-REFACTOR-PLAN.md) 重构；当前说明为旧基线。

> 本文以当前后端源码的 Controller、验收环境 `back-end/deploy/compose.uat.yaml` 与 Nginx 路由为准；产品规划以 [PRD](01-PRD.md)、接口目标以 [接口文档](03-API.md) 为补充。两者不一致时，前端联调以本文的“可用状态”和实际响应为准，并登记差异。

## 1. 目标、范围与现状

前端是一个 Vue 单页应用，包含公众展销、车商管理、平台权限目录管理三个工作域。使用 JavaScript，不使用 TypeScript；组件库使用 Element Plus；视觉采用克制、信息密度高、以任务为中心的 Codex 风格。

首期范围：新车展销、二手车车源及内嵌检测报告、询价线索、二手车拍卖 Demo、组织成员、角色与 Casbin 权限可视化、业务建模器。

二手车检测报告是 `pre_owned_vehicle.inspection_report_json` 的一部分，更新即覆盖，**没有独立报告实体、版本页或报告版本比较功能**。拍卖仅用于演示高并发竞价，不实现保证金、资格预审、支付、合同或过户；已注册且启用的用户可参与，但卖方组织成员不能竞拍其本组织的拍卖。

### 1.1 后端可用性矩阵（2026-08 当前）

| 能力 | 后端源码 | 当前验收环境网关 | 前端处理 |
| --- | --- | --- | --- |
| 注册、登录、刷新令牌 | 已实现 | **可联调**：仅 `/api/v1/auth/*` | 默认走真实接口 |
| 组织、成员与角色 | 已实现 | 未部署、未代理 | MSW Mock，等待服务接入验收编排 |
| 权限配置器与业务建模器 | 已按 2026-08 重构 | **可联调**：`/api/v1/permissions/*`、`/api/v1/role-bindings`、`/api/v1/abac/packages`、`/api/v1/modeler/*` | UAT 使用真实接口；按平台/租户管理边界展示 |
| 新车、二手车、检测报告、线索 | 已实现 | 未部署、未代理 | MSW Mock |
| 拍卖 REST 与 WebSocket | 已实现 | 未部署、未代理 | MSW Mock；不得连接验收环境 WS |
| 仪表盘统计、全局搜索、文件上传 | 未提供接口 | 不可用 | 不开发真实数据页；可保留空态/占位 |

验收环境的 Nginx 当前只转发认证服务。因此 UAT 只从 `VITE_MOCK_DOMAINS` 中移除 `auth`；若移除其他尚未部署的领域，其接口会是 404，这不是前端故障。后端服务上线并增加网关路由后，再移除相应领域 Mock。

## 2. 技术栈与工程约定

| 分类 | 选择 | 说明 |
| --- | --- | --- |
| 框架 | Vue 3、Vite、JavaScript | 不引入 TypeScript |
| 路由/状态 | Vue Router 4、Pinia | 路由守卫、会话、组织上下文、竞拍室 |
| 网络 | Axios | REST、刷新令牌、请求 ID、统一错误处理 |
| UI | Element Plus、`@element-plus/icons-vue` | 表格、表单、抽屉、树、弹窗、分页 |
| 关系图 | AntV G6 | 组织关系、授权依据、影响范围图 |
| 图表 | ECharts | 仅有真实统计接口后启用 |
| Mock/测试 | MSW、Vitest、Vue Test Utils、Playwright | Mock 必须与实际 API 契约一致 |

统一使用 ESLint + Prettier、2 空格缩进。Vue 组件为 PascalCase；页面不得直接使用 Axios；所有接口响应先在 `src/api/` 归一化，再进入页面或 Store。不要把后端原始对象整体透传给子组件。

建议目录：

```text
front-end/
├── src/
│   ├── api/              # http、auth、organization、permission、modeler、vehicle、preowned、lead、auction
│   ├── components/       # common、permission、organization、auction
│   ├── composables/      # usePermission、useOrganization、useAuctionSocket、usePagination
│   ├── constants/        # 状态、字段脱敏、动作码；不保存服务端策略事实
│   ├── layouts/          # PortalLayout、DealerLayout、PlatformLayout
│   ├── mocks/            # handlers 与 fixtures，仅开发/未部署模块使用
│   ├── router/
│   ├── stores/           # auth、organization、ui、auction-room
│   ├── styles/           # tokens.scss、element-theme.scss、base.scss
│   ├── views/            # portal、dealer、platform、errors
│   ├── App.vue
│   └── main.js
├── .env.development
├── .env.uat
└── vite.config.js
```

## 3. 视觉与交互规范

### 3.1 Codex 风格

- 内容和任务优先：一个页面只有一个明显的主操作；其余使用次级按钮、行内操作或更多菜单。
- 低装饰：浅边框、弱阴影、紧凑留白；不要做大幅渐变 Banner、KPI 大屏或无业务含义的卡片墙。
- 管理端采用“左导航 + 顶部上下文 + 主工作区”；列表默认紧凑，详情、审计与权限解释使用右侧抽屉。
- 业务状态必须同时有文案和形状/图标，不能只靠颜色；空态、加载态、403、409、429 必须可理解且可恢复。
- 支持明暗主题。色值只出现在主题文件，业务组件只使用语义 class 与 Element Plus 变量。

```scss
/* src/styles/element-theme.scss */
:root {
  --el-color-primary: #3478f6;
  --el-border-radius-base: 8px;
  --el-border-color: #d9e1ea;
  --el-fill-color-light: #f5f7fa;
  --el-text-color-primary: #1f2937;
  --el-text-color-regular: #526174;
}
html.dark {
  --el-color-primary: #72a7ff;
  --el-border-color: #364354;
  --el-fill-color-light: #202c3b;
  --el-text-color-primary: #edf2f7;
  --el-text-color-regular: #b8c4d3;
}
```

组织页采用左树右详情；组织移动前在弹窗展示新父节点与影响提示。权限配置器拆为“角色配置 / RBAC 策略 / ABAC 权限包 / 敏感字段”页面；业务建模器拆为“平台角色 / 动作 / 资源 / ABAC 实体字段 / ABAC 控制组件”页面。竞拍室固定展示当前价、倒计时和出价入口；出价记录不展示竞买人身份。

## 4. 环境、网关与运行

```bash
npm create vite@latest front-end -- --template vue
cd front-end
npm install
npm install axios pinia vue-router element-plus @element-plus/icons-vue @antv/g6 echarts
npm install -D eslint prettier vitest @vue/test-utils jsdom playwright msw
npm run dev
```

环境变量只填写**网关地址**，浏览器不得直连 MySQL、Redis、Neo4j、RabbitMQ 或微服务端口，也不得写入任何密码。

```dotenv
# .env.development：领域接口尚未本地启动时
VITE_API_BASE_URL=/api/v1
VITE_WS_BASE_URL=ws://localhost:8080
VITE_PROXY_TARGET=http://localhost:8080
VITE_MOCK_DOMAINS=auth,vehicle,lead,auction,organization,permission,modeler

# .env.uat：当前只可真实联调 auth；其他模块仍由 MSW 接管
VITE_API_BASE_URL=/api/v1
VITE_WS_BASE_URL=/ws
VITE_PROXY_TARGET=http://172.26.99.163
VITE_MOCK_DOMAINS=vehicle,lead,auction,organization
```

本地联调使用默认的 `.env.development`：`VITE_LOCAL_SERVICE_PROXY=true` 时，Vite 不经过网关，按路径转发到本机认证 `8101`、组织 `8102`、权限 `8103`、车辆 `8104`、线索 `8105`、拍卖 `8106`。这些服务须先按各自依赖配置启动。离线 UI 开发与 Playwright 使用 `npm run dev:mock`（`.env.mock`），才启用全部领域 MSW。

Mock 按领域启用，不能再使用一个全局开关覆盖全部接口。`auth` 不在 UAT 的 `VITE_MOCK_DOMAINS` 中，因此注册、登录和刷新会走真实网关；其他尚未部署的领域继续由 MSW 接管。待后端完成领域服务部署和 Nginx 路由后，从列表中移除对应领域。Vite 开发代理按 `VITE_PROXY_TARGET` 转发 `/api` 与 `/ws`；UAT 生产构建使用同源 `/api/v1`，由 Nginx 托管。

## 5. 路由与页面边界

| 工作域 | 路由 | 登录 | 当前数据来源 | 页面职责 |
| --- | --- | --- | --- | --- |
| 公众 | `/`、`/vehicles`、`/pre-owned-vehicles` | 否 | 列表接口/Mock | 新车与二手车公开列表、筛选、进入详情 |
| 公众 | `/vehicles/:id`、`/pre-owned-vehicles/:id` | 当前实现需要登录 | REST/Mock | 车辆详情；二手车展示已授权的检测报告字段 |
| 公众 | `/leads/new` | 否 | REST/Mock | 提交询价或预约线索 |
| 公众 | `/auctions`、`/auctions/:id` | 浏览可匿名，出价必须登录 | REST + WS/Mock | 拍卖大厅、竞拍室、出价 |
| 车商 | `/dealer/organizations` | 是 | Mock（待部署） | 组织树、成员、角色分配、启停、移动与删除 |
| 车商 | `/dealer/vehicles` | 是 | Mock（待部署） | 新车创建、编辑、发布与下架 |
| 车商 | `/dealer/pre-owned-vehicles` | 是 | Mock（待部署） | 二手车车源、内嵌检测报告覆盖编辑、发布与下架 |
| 车商 | `/dealer/leads` | 是 | Mock（待部署） | 线索列表、分配、跟进 |
| 车商 | `/dealer/auctions` | 是 | Mock（待部署） | 创建、编辑、提审、确认结果；开始/结束时间随表单保存 |
| 车商 | `/dealer/permissions` | 是 | Mock（待部署） | 角色、权限目录、策略矩阵、关系图、授权预览、审计 |
| 平台 | `/platform/business-modeler` | 是且平台超级管理员 | Mock（待部署） | 资源、动作、字段、属性、关系、API/前端映射的唯一目录 |
| 平台 | `/platform/tenants` | 是且平台超级管理员 | Mock（待部署） | 租户开通：原子创建租户、根组织、首个管理员及租户管理员角色 |

不要实现“报告管理”独立页面、保证金/资格/结算页面、在线支付页面或未经接口支持的仪表盘。前端可隐藏无权限入口，但路由守卫并不是安全边界。

路由 `meta` 至少包含 `title`、`requiresAuth`、`appDomain`、`requiredPermissions`。`requiredPermissions` 只用于体验层；后端 403 才是最终授权结论。进入任何车商页前必须选择有效组织上下文。

## 6. 认证、组织上下文与权限

### 6.1 认证

| 接口 | 使用方式 |
| --- | --- |
| `POST /auth/register` | 注册；按实际响应保存会话 |
| `POST /auth/login` | 登录，获得 `accessToken`、`refreshToken`、`expiresIn` 与用户信息 |
| `POST /auth/refresh` | access token 过期后刷新；并发请求只允许一个刷新动作 |

- API 请求加 `Authorization: Bearer <accessToken>`，并产生 `X-Request-Id`。
- access token 仅存 Pinia 内存；refresh token 使用当前认证接口约定的安全存储方式。切勿记录到日志、URL 或截图。
- 收到一次 401 时，队列等待刷新后重放；刷新失败清空会话并跳转登录页。当前没有后端 logout 接口，退出仅清理前端会话。
- 409 展示“数据已被更新，请刷新后重试”；429 提示稍后重试；403 跳转 `/403`，同时保留请求 ID 便于排查。

### 6.2 组织上下文

管理类请求根据接口需要携带 `X-Organization-Id`，其值只来自用户已选择且有效的组织。组织树接口为 `GET /organizations/tree`；成员接口使用 **`memberships`**，不是旧文档中的 `members`。

切换组织时清空组织范围列表缓存、重新拉取页面数据；不得用前端切换代替服务端组织范围校验。

### 6.3 RBAC、ABAC、ReBAC 的前端边界

- **RBAC（当前可执行）**：Casbin 按角色、租户/组织域、资源、动作做服务端判定。角色和权限目录页用于配置与展示。
- **ABAC**：仅用于 `vehicle`、`pre_owned_vehicle`、`auction`、`organization`、`role`、`organization_user_membership` 的行过滤和列脱敏。配置页只允许租户超级管理员从业务建模器发布的四种数据范围、网络环境、时间段中选择；禁止脚本、SQL 或自由表达式。后端在 SQL 和 JSON 序列化阶段执行，前端不能自行筛选或掩码后当作安全控制。
- **ReBAC**：目前仅应用于 `sales_lead`，用于负责人/管理者关系下的读取、跟进和联系方式展示。关系图仍只用于解释，不能自行根据图谱放行操作。

当前没有“我的完整权限摘要”接口，前端不能把本地 `actionSet` 当作真实策略来源。实现 `usePermission()` 时：配置/Mock 用于菜单、按钮、路由可见性；所有写操作仍必须发送请求并以服务端 403 为准。联调完成后建议后端补充 `GET /me/permission-summary`，返回当前组织下的动作码和字段掩码摘要，供前端做体验层渲染。权限管理入口（角色、策略、矩阵、关系图、审计、ABAC）仅对租户超级管理员和平台超级管理员展示；业务建模器仍只展示给平台超级管理员。

字段脱敏由后端返回脱敏后的值或掩码元数据；前端不得保存、缓存或以 CSS 隐藏未经授权的明文。敏感信息如线索电话、二手车内部检测项须在抽屉关闭时清理临时状态。

## 7. 已实现接口与前端调用约定

所有路径默认以 `/api/v1` 为前缀。列表统一传递 `page`、`pageSize`，不要在前端一次性拉取全部数据。接口请求/响应详细字段以 [接口文档](03-API.md) 及实际返回为准。

### 7.1 组织与权限服务（源码可用，验收未部署）

| 页面能力 | 接口 |
| --- | --- |
| 组织树、创建、编辑、移动、删除 | `GET /organizations/tree`；`POST /organizations`；`PATCH /organizations/{id}`；`PATCH /organizations/{id}/parent`；`DELETE /organizations/{id}?version=` |
| 成员 | `GET /organizations/{id}/memberships`；`POST /organizations/{id}/memberships`；`PUT /memberships/{id}/roles`；`PATCH /memberships/{id}/status`；`DELETE /memberships/{id}` |
| 角色与权限目录 | `GET/POST /roles`；`PATCH/DELETE /roles/{id}`；`GET /permissions/catalog`；`PUT /permissions/roles/{roleId}` |
| 权限可视化 | `GET /permissions/matrix`；`POST /permissions/preview`；`GET /relationships/graph`；`POST /relationships/impact-analysis`；`GET /audits` |

移动、删除、成员状态、角色等带版本字段的写操作必须把页面读取到的 `version` 原样提交；收到 409 时不要静默覆盖。关系图接口只用于可视化和解释，不能当作本地鉴权数据源。

### 7.2 租户开通（源码可用，验收未部署）

平台超级管理员通过 `POST /platform/tenants` 开通租户。前端表单只发送 `tenantCode`、`tenantName`、`adminUsername` 和 `adminPassword`；提交前必须二次确认，成功后立即清空密码，并且只展示后端返回的租户、根组织、管理员账号和角色 ID。该接口的原子结果是租户、根组织、首个管理员账号、租户超级管理员角色和根组织成员关系；重复编码的 `409 TENANT_CODE_EXISTS` 必须提示用户更换编码。

### 7.3 业务建模器（源码可用，验收未部署）

业务建模器只允许平台超级管理员配置。前端隐藏入口并不能赋权；后端由 `CARGO_PERMISSION_PLATFORM_SUPER_ADMIN_USER_IDS` 强制校验，非超级管理员请求会被拒绝。

页面使用平台业务模型配置工作区，按以下顺序组织：

1. `GET /modeler/catalog` 读取当前业务模型。
2. 进入页面先调用 `GET /modeler/schema-scans?limit=50` 并展示最新已保存快照；用户可切换查看过往快照。
3. 点击“拉取数据库结构”调用 `POST /modeler/schema-scans`，得到临时 `snapshotId`、表名和字段名。临时结果不会写入数据库。
4. 前端可编辑每个字段的 `NO_MASKING`、`PARTIAL_MASKING` 或 `FULL_MASKING`；点击“保存当前快照”后调用 `POST /modeler/schema-scans/{snapshotId}/confirm` 写入快照。历史快照只读。
5. `PUT /modeler/catalog` 保存资源实体、动作、字段、属性、关系、API/前端映射。

扫描只能在用户明确点击后执行，页面必须展示快照编号、已保存时间（历史快照）、表名、字段名和敏感级别。扫描结果不会自动写入业务模型；资源目录是 RBAC、ABAC、ReBAC 可视化配置的唯一可选数据源。

### 7.4 车辆、线索与拍卖（源码可用，验收未部署）

| 领域 | 接口 | 前端要点 |
| --- | --- | --- |
| 新车 | `GET/POST /vehicles`；`GET/PATCH /vehicles/{id}`；`POST /vehicles/{id}/publish` | 列表公开；**当前详情接口要求登录和 `vehicle:read`**，公众详情页需处理登录引导/403。 |
| 二手车 | `GET/POST /pre-owned-vehicles`；`GET/PATCH /pre-owned-vehicles/{id}`；`PUT /pre-owned-vehicles/{id}/inspection-report`；`POST /pre-owned-vehicles/{id}/publish` | `inspection_report_json` 作为单表字段整体编辑/覆盖；不支持报告分享或版本历史。当前详情接口要求登录和 `preowned:read`。 |
| 线索 | `POST /leads`；`GET /leads`；`GET /leads/{id}`；`PATCH /leads/{id}/assignee`；`PATCH /leads/{id}` | 创建可匿名；列表、详情、分配、跟进需登录。电话号码等按后端返回进行脱敏展示。 |
| 拍卖 | `GET/POST /auctions`；`GET/PATCH /auctions/{id}`；提审、确认结果；`POST /auctions/{id}/bids` | 开始/结束时间在创建或编辑时设置，无独立排期接口；浏览可匿名，出价必须登录，且每次出价必传 8–128 位 `Idempotency-Key`。 |

新车和二手车必须使用独立 API、页面状态与表单模型：新车是车型信息；二手车是具体单台车源。不要复用成一个含大量可选字段的“大车辆表单”。

出价按钮点击后立即禁用，生成并保留本次 `Idempotency-Key`，网络超时后用同一个 key 重试，成功/失败后再恢复。不得在前端预判“当前价 + 最小加价”后直接显示为成交；以 HTTP 成功结果或实时快照为权威。

## 8. 拍卖实时协议与高并发体验

源码已实现原生 WebSocket：`GET /ws/auctions`，当前验收网关**尚未转发该路径**。浏览器连接时可使用 `?access_token=<accessToken>`；连接后发送：

```json
{"type":"SUBSCRIBE","auctionId":123}
```

服务端只接受订阅，不接受通过 WebSocket 出价；出价一律走 `POST /auctions/{id}/bids`。实时事件的公开字段应仅包含 `type`、`auctionId`、`currentPrice`、`bidVersion`、`endAt`、`status`、`occurredAt`。收到新快照时，如果 `bidVersion` 不小于本地版本才更新界面；重连后重新订阅并以快照纠正状态。

在 UAT 尚未部署 WS 的阶段，竞拍室使用 MSW WebSocket 模拟。若必须无 WS 演示，可在 `RUNNING` 状态每 3–5 秒请求一次 `GET /auctions/{id}`，离开页面立即停止；不要使用高频轮询。连接断开时显示“实时连接已断开，正在重连”，但不阻止用户通过 HTTP 发起出价。

## 9. HTTP 层、Mock 与错误处理

`http.js` 负责：基地址、Authorization、`X-Organization-Id`、`X-Request-Id`、401 单飞刷新、统一错误转换。业务 API 文件只暴露语义函数，例如 `moveOrganization(id, payload)`、`updateInspectionReport(id, report)`、`placeBid(id, amount, idempotencyKey)`。

MSW 按模块开关，fixture 必须覆盖：空列表、分页、401、403、409、429、字段脱敏、组织停用、拍卖延时与重复 `Idempotency-Key`。Mock 只是在当前环境保持开发连续性，不能伪造“服务已经上线”的结论。每个 Mock handler 顶部标记对应真实接口及其部署状态。

错误提示优先使用后端业务文案；技术细节放在可复制的“请求 ID”区域。表单使用 `el-form` 校验，但所有金额、状态迁移、时间、组织归属规则均以服务端校验为准。

## 10. 开发验收清单

- [ ] JavaScript Vue 3 工程、Element Plus 主题、明暗模式与基础布局可运行。
- [ ] 注册、登录、刷新、401 处理在 UAT 真实联调通过。
- [ ] 组织/权限/车辆/线索/拍卖页面完成 MSW 契约测试，且清晰标注“待后端部署”。
- [ ] 新车与二手车表单、详情、列表独立；检测报告为二手车内嵌覆盖编辑。
- [ ] 出价具备幂等键、禁用重复提交、409/429/网络超时提示与实时快照纠正。
- [ ] 角色、动作、ABAC 条件、关系图、业务建模器均不在前端自行放权；非平台超级管理员无法看到编辑入口。
- [ ] 组织移动/删除与重要编辑处理版本冲突，不自动覆盖。
- [ ] `npm run lint`、单元测试、关键 Playwright 路径通过；接口可用性变更同步更新 [开发进度表](07-DEVELOPMENT-PROGRESS.md)。

## 11. 前后端协作规则

后端新增/修改接口时，必须同时给出路径、请求体、响应体、错误码、鉴权动作码、组织上下文、字段脱敏规则、分页与幂等要求；前端据此更新 API adapter、MSW 和本文件。前端发现“接口文档、源码、UAT 网关”任一不一致时，在进度表登记后再联调，不以猜测补齐协议。
