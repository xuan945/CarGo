# CarGo 功能规格说明书（FSD）

> 【2026-08 权限重构】RBAC/ABAC 运行时链路、组织角色边界和权限服务职责将按 [重构计划](11-PERMISSION-REFACTOR-PLAN.md) 替换。

> 权限实施细节以 [权限实施设计](10-PERMISSION-IMPLEMENTATION-DESIGN.md) 为准。

## 权限实现基线（2026-08 修订）

### 决策边界

| 控制模型 | 适用资源 | 执行位置 | 职责 |
| --- | --- | --- | --- |
| RBAC | 全部受保护 API | HTTP 入口 | Casbin 按角色、租户域、资源和动作进行粗粒度拒绝；不负责 SQL 数据范围或字段掩码。 |
| ABAC 行级 | `vehicle`、`pre_owned_vehicle`、`auction`、`organization`、`role`、`organization_user_membership` | MyBatis-Plus `DataPermissionHandler` 或 MyBatis Interceptor + JSqlParser | 由当前用户组织属性和租户策略追加 SQL 条件；不维护 API 与表的映射。 |
| ABAC 列级 | 同上 | Jackson JSON 序列化 | 按租户独立敏感列标记及网络/时间条件，对不满足条件的字段抹除或掩码。 |
| ReBAC | 不使用 | - | Lead 使用 RBAC 加 `owner_user_id`/`organization_id` 归属校验。 |

固定调用链：`HTTP 请求 → RBAC API 入口拦截 → ABAC SQL 行过滤 → ABAC JSON 列级脱敏 → 响应`。RBAC 与 ABAC 分离：RBAC 通过业务建模器的“API—行为”映射识别入口动作；ABAC 根据 SQL 实际访问的表/资源执行，二者没有 API 到数据库表的维护映射。

### 管理边界

- 权限管理（角色、Casbin 策略、ABAC 租户策略、权限矩阵、关系图、审计）只允许平台超级管理员或当前租户 `TENANT_SUPER_ADMIN`。
- 业务建模器只允许平台超级管理员；其职责是发布系统级候选项，不能编辑任何租户策略或业务数据。
- 租户超级管理员只能在已发布候选项内选择属性、数据范围和脱敏条件；不能输入 SQL、SpEL、JavaScript、Casbin matcher 或任意表达式。

### 业务建模器新增的系统级候选项

`abacCapabilities` 是目录快照的一部分，必须包含：

```json
{
  "rowScopeModes": ["OWN_ORGANIZATION", "TENANT", "ORGANIZATION_AND_DESCENDANTS", "SELF"],
  "columnConditionAttributes": ["environment.network", "environment.time"],
  "columnConditionAttributes": ["environment.network", "environment.time", "environment.device", "environment.browser"]
}
```

四种行级范围分别表示：本组织、租户内全部资源、本组织及下级组织、用户级。用户级必须配置实体中用于与当前用户 ID 比较的字段。列级条件支持网络环境、时间段、设备类型和浏览器。

### 租户 ABAC 策略

每个租户一份带乐观锁版本号的策略快照：`selectedAttributes`、`rowPolicies`、`columnPolicies`。行策略按 `roleId + resourceType + action` 选择四种范围之一；列策略按 `roleId + resourceType + fieldCode` 定义掩码和环境条件。列敏感性与处理方式按租户独立保存，不能写入全局字段模型后影响其他租户。

业务服务在认证完成后建立不可变 `AbacRequestContext`（用户、租户、所属组织、下级组织集合、请求网络、当前时间）；数据访问插件从该上下文读取策略并用 JSqlParser 为 `SELECT/UPDATE/DELETE` 追加租户与范围谓词。所有手写 SQL 必须使用表别名，且资源表必须含 `tenant_id`、`organization_id`；缺失上下文或无法解析 SQL 时默认拒绝，不允许降级为无过滤查询。

响应脱敏不得靠前端隐藏。Jackson `BeanSerializerModifier` / 字段 Serializer 根据当前策略评估网络、时间和角色，执行 `FULL_MASK`、`PARTIAL_MASK` 或字段抹除；缓存、审计和日志不得保留未经许可的明文。

## 1. 系统组成

| 服务 | 职责 | 主要依赖 |
| --- | --- | --- |
| API Gateway | JWT 校验、路由、限流、组织上下文传递 | Redis、认证服务 |
| IAM/权限中心 | 用户、角色、业务建模资源目录、Casbin 策略与关系元组、授权审计 | MySQL、Redis、RabbitMQ |
| 图谱服务 | ReBAC 路径解释、关系图展示与权限影响分析 | Neo4j、RabbitMQ |
| 组织服务 | 租户/集团/门店树和成员关系 | MySQL |
| 车辆服务 | 新车、二手车具体车源、内嵌检测报告、发布管理 | MySQL、对象存储、ES |
| 线索服务 | 询价、预约、分配、跟进 | MySQL、MQ |
| 拍卖编排服务 | 二手车拍卖配置、结拍、成交结果 | MySQL、Redis、RabbitMQ |
| 竞价服务 | Redis Lua 原子竞价和事件生成 | Redis Cluster、RabbitMQ |
| 推送服务 | WebSocket 房间订阅与竞价状态广播 | MQ、Redis |
| 搜索服务 | 车辆检索索引与查询 | Elasticsearch |
| 通知/审计服务 | 短信/站内信任务、不可变审计日志 | RabbitMQ、MySQL |

## 2. 前端模块

### 2.1 公众展销端

- 首页、新车/二手车筛选、品牌/价格/车龄/里程筛选、详情与二手车内嵌检测报告摘要。
- 新车询价与试驾预约；二手车拍卖大厅和竞拍室。
- 仅显示已发布车辆。访问报告、完整联系方式、出价操作均调用后端授权接口。

### 2.2 车商管理端

- 工作台：库存、待审核、待处理线索和进行中拍卖。
- 组织与成员、新车、二手车车源/内嵌报告、线索、拍卖、统计和审计模块。
- 路由与按钮按权限点渲染，但后端接口始终重复鉴权。
- 权限中心提供角色矩阵（角色 × 菜单/接口/动作）、数据范围、字段脱敏和临时共享四个可视化配置页；保存前展示将新增/移除的策略及受影响用户数。
- 组织管理同时提供树形视图和关系图视图。树形视图用于创建、编辑和拖拽调整上下级；关系图将组织、成员、角色、资源共享关系按节点和边展示，并可按关系类型筛选。

### 2.2.1 组织、成员与角色生命周期

- `POST /platform/tenants` 是唯一租户开通入口，必须经权限中心的“配置平台超级管理员”受信校验，不能由普通 Casbin 策略授予。组织服务创建 `PROVISIONING` 租户和 `GROUP` 根组织，调用认证服务创建 BCrypt 管理员账号、调用权限中心创建不可删除的 `TENANT_SUPER_ADMIN` 及 `*/*/TENANT` 策略，最后写入成员关系并激活租户；管理员密码不出现在响应、事件或审计载荷中。
- 组织编辑仅允许修改 `name`、`org_type`、`status`。同父组织名称唯一；类型变更必须通过组织类型层级校验。组织停用时递归阻断下级组织的管理写操作与成员组织会话；恢复组织不自动恢复已停用成员。
- 移动组织在事务内锁定源节点、目标父节点和被移动子树，验证同租户、目标非自身/后代、调用人具备源与目标范围的 `organization:move`；更新 `parent_id`、`path` 与组织祖先关系。提交后发送 `organization.changed`，权限中心和图谱服务据此刷新关系投影与权限缓存。
- 删除为逻辑删除：仅允许叶子组织且不存在有效成员、未完结拍卖、待处理车辆/线索时执行。删除写审计和 `organization.deleted` 事件；不能以删除绕过停用、审计或数据保留要求。
- 用户成员关系列表按组织分页查询，默认仅返回账号 ID、显示名、关系状态、组织内角色和加入时间，手机号等敏感字段另行脱敏。移除成员关系删除该组织下的 `organization_membership_role` 和对应关系元组；停用成员关系保留记录但将状态置为 `INACTIVE`，两者均发布 `membership.changed` 以失效权限缓存。
- 新增成员时，组织服务同步调用认证服务的内部账号查询接口，并以短 TTL 缓存肯定结果；认证服务不可用时拒绝写入，不降级为盲目创建关系。调用结果不得包含密码、手机号等敏感字段。
- 角色分为平台内置角色和租户自定义角色。角色 CRUD 由权限中心唯一写入；角色的名称、描述、数据范围和细粒度权限在可视化配置页维护。内置角色不可删除；删除自定义角色前必须无成员绑定，修改/删除均广播 `policy.changed` 并记录前后策略快照。

### 2.3 平台管理能力

- 平台超级管理员维护业务资源目录；授权管理员按租户范围检索审计记录。

## 3. Casbin 授权设计

### 3.1 请求决策

业务服务在资源读取和写入前调用本地 Casbin Enforcer：

```text
enforce(subject, tenant, organization, resourceType, resourceId, action, context)
```

- `subject`：用户 ID、当前角色和认证状态。
- `tenant/organization`：请求当前组织及资源归属组织。
- `resourceType/resourceId/action`：如 `vehicle/123/publish`。
- `context`：时间、IP、VPN 标记、资源状态、账号状态、限流状态和敏感字段等级。

策略结果包括 `allow`、`deny`、`mask_phone`、`mask_cost`。服务端根据结果过滤字段；拒绝和脱敏读取都写审计。

### 3.2 模型职责

| 模型 | Casbin 实现 | 业务示例 |
| --- | --- | --- |
| RBAC | `g(user, role, domain)` | 评估师有 `preowned:update`，销售有 `lead:follow` |
| ABAC | matcher 读取 `context` | 时间窗外、账号停用或限流命中的出价拒绝；外网访问成本字段脱敏 |
| ReBAC | `g2`/关系表适配器计算资源关系；Neo4j 提供路径解释与图分析 | 集团管理员经组织祖先关系查看下级门店车源；阻止卖方组织成员竞拍本方拍卖 |

权限中心是策略写入的唯一入口。策略和关系变化写入 MySQL 后通过 RabbitMQ 广播版本号；所有服务本地缓存按版本失效、拉取并热更新。高频竞价不远程调用权限中心：账号启用状态和卖方组织成员集合在开拍前写入 Redis，竞价 Lua 只检查快照状态。

细粒度权限点采用 `资源类型:动作` 命名，例如 `organization:update`、`organization:move`、`organization:delete`、`member:read`、`member:remove`、`member:disable`、`role:create`、`role:update`、`role:delete`、`role:assign`。每个接口在网关完成身份校验后，仍由业务服务带上资源归属组织和 ABAC 上下文执行 Casbin 决策；UI 菜单与按钮只能根据同一权限目录隐藏或禁用，不能替代后端鉴权。

### 3.3 可视化配置与展示

- 前端不允许直接编辑 Casbin CSV、matcher 或任意表达式。管理员通过受控表单选择主体（角色/用户/组织）、资源类型、动作、数据范围、属性条件和有效期；后端将表单编译为 `casbin_rule` 与 `relation_tuple`。
- ABAC 条件首期只支持预置字段和运算符：请求时间窗、拍卖状态、账号状态、用户/IP/拍卖限流状态、VPN/IP 区域和字段敏感级别；不支持自定义脚本，防止策略越权和运行时不确定性。
- “权限预览”输入目标用户、组织和资源，返回允许/拒绝、匹配的角色/关系/属性条件和脱敏字段；预览为只读模拟，不产生审计数据变更。
- “关系图”显示组织树、成员归属、角色授予、二手车报告共享和拍卖卖方归属。默认只显示当前管理员有权查看的节点；跨租户边一律禁止创建和展示。
- 不使用 Neo4j 或关系元组授权；组织树和用户归属以关系型数据库为唯一事实来源。

### 3.4 业务建模器与目录发布

- 业务建模器的草稿、校验、编辑和发布能力仅 `PLATFORM_SUPER_ADMIN` 可访问。已发布目录可由既有权限配置页以只读方式查询，作为角色策略表单的选项来源。它配置资源目录而非业务数据模型：资源必须映射到既有服务、实体和字段，不能通过该功能创建表、字段、接口或前端页面。
- 资源目录由实体、动作、字段、属性、关系、API 映射和前端功能映射组成；配置统一保存在权限中心。目录草稿可多次编辑，发布时整体校验并生成单一 `catalog_version`，避免动作已发布而字段/映射未发布的半成品状态。
- 平台超级管理员可在目录草稿中手动选择已登记的业务服务数据源，直接扫描其数据库元数据。扫描仅查询 `information_schema` 的表、列、主键、外键与索引，生成实体/字段候选和目录差异；不读取业务表记录、不执行 DDL、不自动发布或删除模型对象。
- 扫描结果必须由平台超级管理员在“权限目录管理”页面确认后，选择性应用到草稿。扫描可自动识别 `id`、`tenant_id`、`organization_id`、`owner_user_id`、`status`、`version` 等候选字段；动作、敏感等级、脱敏策略、ABAC 属性语义和 API/前端映射均须人工配置。
- 角色策略编辑器、属性条件表单和关系路径选择器只调用已发布目录。保存策略时，权限中心再次校验 `permissionCode`、`scopeModes`、属性操作符/取值和关系路径均属于当前目录版本。
- 发布后权限中心通过 RabbitMQ 发布 `permission.catalog.changed`（包含目录版本号）；网关、业务服务和前端权限摘要缓存按版本失效。目录变更不自动改变既有角色策略：若废弃对象仍被策略或映射引用，发布应拒绝并返回引用清单。

## 4. 竞价与结拍详细规则

### 4.1 状态机

```text
DRAFT → PENDING_REVIEW → RUNNING → SETTLING
                         ↘ CANCELLED  ↙       ↘ SUCCESS / FAILED
```

- 拍卖开始/结束时间随草稿创建或编辑保存；不提供独立排期接口或 `SCHEDULED` 状态。审核通过且开始时间到达后进入 `RUNNING`。
- 每次请求由 `idempotencyKey` 去重；键与拍卖 ID、注册用户绑定，保留至少 24 小时。
- Redis Key 按 `auction:{id}` 保存当前价、领先方、版本、结束时间、最小加价和卖方组织成员集合；Lua 验证状态、时间、账号启用、卖方回避、报价、限流和幂等键后递增版本并写出价事件。
- 竞价成功后立即返回版本号。事件经可靠 Outbox 投递 RabbitMQ；持久化消费者依据 `bid_no` 幂等写入 `auction_bid`，并按 Redis 返回的拍卖版本处理乱序或重复事件。
- 延时结拍使用带版本的延迟消息。消费者读取 Redis/数据库最终版本；若结束时间已改变或状态非 `RUNNING`，丢弃旧任务。
- 结拍以分布式锁和乐观版本实现一次性状态转换。Redis 故障恢复时，从已持久化事件重建拍卖热状态并暂停接收新价，重建完成再放行。

### 4.2 防滥用

- 网关按用户、IP、拍卖 ID 分层限流；竞价服务按注册用户和标的二次限流。
- 账号启用状态和卖方组织成员关系在开拍前写入竞价快照；相关状态变化通过事件快速刷新或删除缓存。

## 5. 缓存、消息与一致性

- Caffeine：品牌车型、低频角色权限、组织祖先链；短 TTL + 版本失效。
- Redis：会话、限流、新车/二手车详情热点、竞价状态、账号与卖方回避快照；详情使用 Cache-Aside，更新时删缓存并异步刷新索引。
- RabbitMQ：使用持久化 topic exchange `cargo.events` 发布 `bid.accepted`、`auction.extended`、`auction.settled`、`vehicle.changed`、`policy.changed`、`audit.created`。每个消费者域使用独立持久化队列，失败消息经 TTL 重试队列进入 `cargo.dlx` 死信交换机；消费者必须幂等、可重试并有死信告警。
- Redis Pub/Sub 只可加速推送，不作为出价或结拍的唯一传输通道。

## 6. 可用性与可观测性

- Gateway、竞价服务、推送服务和消费者均无状态化并可独立水平扩容；WebSocket 使用一致性哈希/会话目录将房间事件路由到连接节点。
- 指标包括：接口 QPS/错误率/P95、Redis Lua 失败率、MQ 消费堆积、结拍延迟、WebSocket 在线数/推送延迟、Casbin 拒绝率和跨租户访问拒绝数。
- 核心告警：竞价事件积压、结拍任务延迟、权限策略不同版本、Redis 集群故障、同一拍卖出现版本跳变。
