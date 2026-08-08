# CarGo 业务建模器设计

> 【2026-08 权限重构】本文件的目录版本、资源动作组合、关系模型和扫描结果消费方式将按 [重构计划](11-PERMISSION-REFACTOR-PLAN.md) 整体替换。

## 1. 定位与边界

业务建模器是 `cargo-permission-service` 内的内部配置能力。它维护“哪些对象可以被授权、如何被授权、由哪些接口和前端功能使用”的平台级资源目录，为 RBAC、ABAC、ReBAC 的可视化配置提供唯一可选数据源。

它不是低代码平台：不能创建数据库表、字段、业务实体、CRUD 接口、页面或工作流；也不能修改已有业务数据。资源目录只描述已经由业务服务实现并登记的资源。

仅 `PLATFORM_SUPER_ADMIN` 可读取草稿、编辑、校验、发布或废弃目录。此限制在权限中心内硬编码校验，不仅依赖可配置的 `business_model:*` 策略，防止通过修改目录自我提权。持有 `permission:read` 的管理员只能在权限配置页面读取已发布目录中、且其管理范围允许的选项。

## 2. 目录版本与发布

```text
超级管理员编辑 DRAFT
  → 全量校验 VALIDATED
  → 原子发布 PUBLISHED（唯一活动版本）
  → RabbitMQ: permission.catalog.changed(version)
  → 权限中心/业务服务/前端缓存按版本刷新
```

- 所有目录对象绑定同一 `catalogVersion`；发布的是不可变全量快照，而非逐条即时生效。
- 数据库扫描只向 `DRAFT` 写入候选项和差异，不改变 `PUBLISHED` 目录。超级管理员在差异页勾选要新增、更新或忽略的项后，才将结果应用到草稿。
- 已发布对象只能新建下一草稿版本修改；不允许就地修改。旧版本保留供审计、权限预览和回滚。
- 废弃资源、动作、字段、属性或关系前，校验角色策略、API 映射、前端映射和关系规则的引用。存在引用时拒绝发布并返回引用清单；先迁移或删除引用后再发布。
- 发布操作记录操作者、前后快照、校验结果、影响策略数量，并写审计；发布成功后使 Casbin 目录缓存及前端权限目录缓存失效。
- 回滚不修改历史版本，而是复制目标 `PUBLISHED/SUPERSEDED` 快照、重新执行引用校验并生成新的递增 `PUBLISHED` 版本。
- 目录发布、回滚和审计统一先写入 `permission_outbox_event`，事务提交后异步发布，消息发送失败保留重试状态。

## 3. 建模对象

### 3.1 资源实体

每个资源定义 `resourceType`、显示名称、所属服务、物理实体/表名、`tenantField`、`organizationField`、`primaryKeyField`、状态和模型版本。需要数据范围控制的资源必须可追溯到 `tenantId` 与 `organizationId`；平台全局资源可显式标记 `scope=PLATFORM`，不伪造组织字段。

首期资源目录：

| resourceType | 业务实体 | ownerService | 数据范围 |
| --- | --- | --- | --- |
| `tenant` | `tenant` | `cargo-organization-service` | 平台级 |
| `organization` | `organization` | `cargo-organization-service` | 租户 + 组织 |
| `membership` | `organization_user_membership` | `cargo-organization-service` | 租户 + 组织 |
| `role` | `role` | `cargo-permission-service` | 平台或租户 |
| `business_model` | 资源目录表 | `cargo-permission-service` | 平台级 |
| `vehicle` | `vehicle`（新车） | `cargo-vehicle-service` | 租户 + 新车门店 |
| `preowned` | `pre_owned_vehicle`（二手车车源） | `cargo-vehicle-service` | 租户 + 二手车门店 |
| `lead` | `lead` | `cargo-lead-service` | 租户 + 组织 |
| `appointment` | `appointment` | `cargo-lead-service` | 租户 + 组织 |
| `auction` | `auction` | `cargo-auction-service` | 租户 + 二手车门店 |
| `audit` | `audit_log` | `cargo-audit-service` | 平台或租户 + 组织 |

`auction_bid` 是拍卖聚合的过程实体，不单独授予通用 CRUD；成交/流拍结果直接保存于 `auction` 主表，通过 `auction:bid`、`auction:read`、`auction:confirm` 等稳定动作受控。检测报告是 `preowned.inspection_report_json`，不是 `report` 资源；拍卖 Demo 没有 `qualification` 资源。

### 3.1.1 数据库实体与属性扫描

平台超级管理员在“权限目录管理 → 数据库扫描”中手动发起扫描。权限中心使用当前权限服务的数据源直接查询 MySQL `information_schema`：

- `tables`：目标业务 schema 中的表名；跳过系统库和视图。
- `columns`：每张表的全部字段名。

扫描器不得执行 `SELECT <业务字段>`、`INSERT/UPDATE/DELETE`、DDL、存储过程或跨数据库扫描。扫描请求、快照确认与结果查看均要求平台超级管理员，并写入审计。

每次扫描都会生成临时 `scanId`，表名、字段名及默认 `NO_MASKING` 敏感级别只返回前端展示。管理员在前端将字段设置为 `NO_MASKING`（无需遮蔽）、`PARTIAL_MASKING`（部分遮蔽）或 `FULL_MASKING`（全部遮蔽）后确认，才以该编号写入快照表。它不会自动生成或发布权限点，也不会推断 ABAC、ReBAC、API 或前端映射语义。

### 3.2 资源动作

资源类型与 ABAC 实体字段联动：当资源状态为 `DISABLED`，或资源未启用 `abacProtected` 时，ABAC 实体、字段和租户权限包配置均保留但运行时不生效；解析接口返回 `ABAC_NOT_ENABLED`，不施加行级范围或字段遮蔽。资源重新启用后可恢复使用原有 ABAC 配置。

动作类型由平台统一维护。每个资源通过 `permission_resource_action` 多选关联可用动作；只有已关联且启用的资源—动作组合可以配置角色权限、绑定 API，并加载到 Casbin 策略。

动作使用稳定的 `permissionCode = resourceType:action`，不使用 URL 作为权限标识。每项定义显示名、可选数据范围 `SELF/ORGANIZATION/DESCENDANT_ORGANIZATIONS/TENANT/PLATFORM`、是否支持 ABAC 与状态。

| 资源 | 首期动作 |
| --- | --- |
| `organization` | `read/create/update/move/delete` |
| `member` | `read/create/disable/remove` |
| `role` | `read/create/update/delete/assign` |
| `business_model` | `read/manage/publish` |
| `vehicle` | `read/create/update/publish` |
| `preowned` | `read/create/update/publish` |
| `lead` | `read/assign/follow` |
| `appointment` | `read/create/update/cancel` |
| `auction` | `read/create/update/submit/review/bid/confirm` |
| `audit` | `read` |

目录不允许自定义任意动作字符串。业务代码声明的权限点、后端 API 映射和初始内置角色策略必须在 CI 中与已发布目录进行一致性校验。

### 3.3 字段与敏感分级

字段模型定义 `fieldCode`、资源、物理字段、数据类型、敏感等级、脱敏能力/策略、是否可作条件。敏感等级固定为 `PUBLIC/INTERNAL/SENSITIVE/HIGHLY_SENSITIVE`；脱敏策略固定为 `FULL_MASK/PARTIAL_MASK/ROLE_VISIBLE`，不支持自定义脱敏脚本。

首期关键字段：

| fieldCode | 数据类型 | 敏感等级 | 用途 |
| --- | --- | --- |
| `lead.phone` | STRING | HIGHLY_SENSITIVE | 脱敏展示；仅负责人和授权管理员可完整查看 |
| `vehicle.listedPrice` | DECIMAL | PUBLIC | 展销展示与筛选 |
| `preowned.vin` | STRING | HIGHLY_SENSITIVE | 默认脱敏，仅授权人员按需读取 |
| `preowned.acquisitionCost` | DECIMAL | HIGHLY_SENSITIVE | 仅成本权限角色可见 |
| `preowned.inspectionReportJson` | JSON | INTERNAL | 内嵌报告的字段级读写与脱敏控制 |
| `auction.reservePrice` | DECIMAL | HIGHLY_SENSITIVE | 不对公众或竞拍用户返回 |
| `auction.currentPrice` | DECIMAL | PUBLIC | 拍卖大厅和竞拍室展示 |

### 3.4 属性条件

属性条件仅允许预定义的键、类型、操作符和枚举值；不支持 SpEL、JavaScript、SQL、Casbin matcher 片段或任意表达式。

| attributeKey | sourceType | 允许操作符 | 示例 |
| --- | --- | --- | --- |
| `user.status` | USER | `EQ/IN` | `ACTIVE` |
| `organization.status` | RESOURCE | `EQ` | `ACTIVE` |
| `resource.status` | RESOURCE | `EQ/IN` | `DRAFT`、`PUBLISHED`、`RUNNING` |
| `request.time` | REQUEST | `WITHIN_TIME_RANGE` | 工作时间 |
| `request.vpn` | REQUEST | `EQ` | `true` |
| `request.ipRegion` | ENVIRONMENT | `IN/NOT_IN` | 允许区域 |
| `rateLimit.status` | ENVIRONMENT | `EQ` | `ALLOW` |
| `field.sensitivityLevel` | RESOURCE | `EQ/IN` | `SENSITIVE` |

### 3.5 关系

关系模型只定义关系类型及其投影方式；业务服务才是关系事实的写入方。权限中心将有效关系写入 `relation_tuple`，图谱服务异步投影 Neo4j；竞价热路径使用 Redis 快照，不等待图谱。

| relationCode | subjectType → objectType | ownerService | projectionMode | 用途 |
| --- | --- | --- | --- |
| `MEMBER_OF` | `USER → ORGANIZATION` | 组织服务 | 关系元组 + 图数据库 | 组织归属 |
| `HAS_ROLE` | `USER → ROLE` | 组织/权限服务 | 关系元组 + 图数据库 | 域内角色 |
| `PARENT_OF` | `ORGANIZATION → ORGANIZATION` | 组织服务 | 组织路径/闭包 + 图数据库 | 下级组织继承 |
| `OWNS_VEHICLE` | `ORGANIZATION → VEHICLE` | 车辆服务 | 关系元组 + 图数据库 | 新车归属 |
| `OWNS_PREOWNED` | `ORGANIZATION → PREOWNED` | 车辆服务 | 关系元组 + 图数据库 | 二手车车源归属 |
| `LEAD_ASSIGNEE` | `USER → LEAD` | 线索服务 | 关系元组 + 图数据库 | Lead 当前负责人关系 |
| `LEAD_MANAGER` | `USER → LEAD/ORGANIZATION` | 线索服务/组织服务 | 关系元组 + 图数据库 | Lead 管理者关系 |
| `AUCTIONED_AS` | `PREOWNED → AUCTION` | 拍卖服务 | 关系元组 + 图数据库 | 车源与拍卖关联 |
| `ASSIGNED_TO` | `LEAD → USER` | 线索服务 | 关系元组 + 图数据库 | 销售线索范围 |

Lead ReBAC 只允许使用 `LEAD_ASSIGNEE`、`LEAD_MANAGER` 等已发布 Lead 关系类型。关系定义可标明到期、逻辑撤销或删除模式，但不能让管理员在业务建模器中伪造关系事实；拍卖卖方回避由拍卖业务规则处理，不作为 ReBAC 授权路径。

### 3.6 API 与前端映射

API 映射定义权限点、服务、HTTP 方法、路径模板和资源 ID 来源；前端映射定义应用域、路由、菜单/按钮唯一键。一个 API 可同时要求基础动作和额外 ABAC/ReBAC 约束，但最终授权始终在后端执行。

| permissionCode | 后端 API | 前端映射 |
| --- | --- | --- |
| `preowned:update` | `PATCH /api/v1/pre-owned-vehicles/{id}` | `/dealer/pre-owned-vehicles/:id/edit`、`preowned-edit-button` |
| `preowned:update` | `PUT /api/v1/pre-owned-vehicles/{id}/inspection-report` | `/dealer/pre-owned-vehicles/:id/report`、`report-save-button` |
| `lead:follow` | `PATCH /api/v1/leads/{id}` | `/dealer/leads`、`lead-follow-button` |
| `auction:bid` | `POST /api/v1/auctions/{id}/bids` | `/auctions/:id`、`auction-bid-button` |
| `organization:move` | `PATCH /api/v1/organizations/{id}/parent` | `/dealer/organizations`、`organization-move-button` |

后端采用权限注解/拦截器或显式授权调用绑定 `permissionCode`，CI 对照已发布目录检查映射存在且路径/HTTP 方法一致。前端路由守卫与按钮只能消费目录映射，不得自行发明权限码；映射缺失时后端保持拒绝，前端不展示可操作入口。

## 3.7 扫描接口

扫描接口均在 `/api/v1/modeler` 下，仅允许平台超级管理员。即使目录策略错误配置，权限中心也必须根据登录身份的内置平台超级管理员标记再次拒绝非超级管理员。

| 接口 | 行为 |
| --- | --- |
| `POST /schema-scans` | 扫描当前数据库，返回临时 `scanId`、表名和字段名 |
| `POST /schema-scans/{scanId}/confirm` | 确认前端编辑后的字段敏感级别，并写入数据库快照 |
| `GET /schema-scans/{scanId}` | 返回内存中的临时扫描结果或已确认的字段快照 |

扫描超时或元数据权限不足时不保存快照，也不影响已发布目录。

开发环境可使用 `credentialSecretRef=permission-primary-datasource` 复用权限服务 `application.yml` 中保留环境变量覆盖能力的主数据源配置；该别名仅允许扫描完全相同的 JDBC 地址。其他数据源仍由部署系统按 `credentialSecretRef` 注入只读账号，不在目录表保存密码。

## 4. 校验、运行时与审计

- 发布校验：编码全局唯一；动作指向有效资源；字段、属性和关系端点存在；范围模式与资源归属字段兼容；API 方法/路径不重复；前端 `routePath + elementKey` 不重复；无失效引用。
- 策略保存校验：动作、可选范围、字段脱敏、属性条件和关系路径必须来自当前 `PUBLISHED` 目录；不允许手写未登记的 Casbin 规则。
- 运行时：业务服务仍用本地 Casbin/Redis 快照做授权。目录用于约束“可配置项”和辅助校验，不在高并发竞价请求中远程查询权限中心。
- 审计：草稿修改、校验、发布、废弃、回滚及所有被拒绝的目录操作均写审计，记录目录版本、操作者、请求 ID、差异摘要与影响数量。
