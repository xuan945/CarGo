# 图数据库与关系推导设计

> 【2026-08 权限重构】ReBAC、关系元组授权及 Neo4j 权限推导将被移除；后续图数据库用途以 [重构计划](11-PERMISSION-REFACTOR-PLAN.md) 为准。

## 1. 结论与定位

引入 **Neo4j**，但限定为 IAM 图谱服务：用于 Lead ReBAC 关系解释、权限可视化和影响分析。MySQL 仍保存车辆、拍卖、出价、组织等业务主数据；Redis 仍是竞价热状态；Casbin 仍是最终的 RBAC 授权决策器。

图数据库不是一期组织树的替代品。集团—子公司—门店是单父节点树，MySQL 的 `parent_id + path` 可高效完成直接上下级、树展示和常规数据范围查询。图数据库的价值在于跨越多种节点和关系、需要多跳推导、路径解释或图算法的场景。

## 2. 适合图推导的场景

| 场景 | 图模型与推导 | 是否进入一期 |
| --- | --- | --- |
| 多级组织数据范围 | `(用户)-[:MEMBER_OF|MANAGES]->(组织)-[:PARENT_OF*]->(门店)-[:OWNS]->(新车/二手车车源/线索)`；推导某用户可管理的资源组织 | 是；MySQL 路径可做快速候选集，Neo4j 用于关系解释/复杂关系 |
| Lead 负责人关系 | `(用户)-[:LEAD_ASSIGNEE]->(线索)`；推导是否可读取、跟进及查看联系方式 | 是 |
| 卖方回避竞拍 | `(用户)-[:MEMBER_OF]->(卖方组织)-[:OWNS]->(二手车车源)-[:AUCTIONED_AS]->(拍卖)`；推导并阻止卖方组织成员竞拍本方标的 | 是；授权热路径以 Redis 快照为准 |
| 权限影响分析 | 修改某个组织节点或角色后，沿成员、角色、资源归属和共享关系计算受影响主体与资源 | 是 |
| 车源、客户、渠道推荐 | 车辆、品牌偏好、线索、门店、成交结果的相似关系和社区 | 二期；需脱敏、用户同意与数据合规设计 |

## 3. 不适合图数据库的场景

- 竞价原子校验、报价排序、最高价更新和结拍：继续使用 Redis Lua、RabbitMQ、MySQL。图查询延迟和图写入不适合处于该强一致热路径。
- 车辆列表检索：继续使用 Elasticsearch；图数据库不替代多条件搜索、聚合和排序。
- 订单、出价、审计明细：继续使用 MySQL 分区表；图中只存必要的关系与索引属性，不复制高频流水。
- 纯组织树展示：默认走组织服务；仅在展示跨组织共享、角色和资源关系时请求图谱服务。

## 4. 边界与一致性

```text
权限中心写入角色/关系 → MySQL（策略、关系、审计）→ Outbox → RabbitMQ
                                                       ├→ Casbin 服务本地缓存失效
                                                       └→ 图谱服务同步 Neo4j 投影

权限预览/关系图 → 图谱服务（Neo4j） + Casbin 策略解释
线上资源鉴权     → Casbin + MySQL/Redis 账号/卖方回避快照（不等待 Neo4j）
```

- `relation_tuple` 是授权关系的事务事实来源；Neo4j 是可重建的关系投影。这样即使图谱服务延迟或故障，撤销权限、卖方回避和数据隔离仍可靠。
- 权限服务消费 `membership.changed` 与 `organization.status.changed`，幂等投影 `User`、`Organization`、`Role` 节点及 `MEMBER_OF`、`HAS_ROLE` 关系；关系图查询优先读取 Neo4j，连接不可用时降级到当前租户的 `relation_tuple`。
- 权限中心对“撤销”先提交 MySQL 关系删除和审计，再同步使 Casbin 缓存失效；图谱消费延迟只影响图展示和预览的短暂陈旧，页面标记投影版本与更新时间。
- Neo4j 节点和边禁止存手机号、VIN、成本、检测内容、出价金额等敏感/高频明细；只保存外部业务 ID、类型、租户 ID、状态和推导所需的有效期。
- 所有 Cypher 查询必须携带 `tenantId` 约束。图谱服务按调用者权限过滤节点和边，禁止把原始图数据库或 Cypher 能力暴露给管理端。

## 5. 图模型

### 节点

`Tenant`、`Organization`、`User`、`Role`、`Vehicle`（新车）、`PreOwnedVehicle`、`Auction`。

### 边

| 边 | 属性 | 说明 |
| --- | --- | --- |
| `PARENT_OF` | `tenantId` | 组织层级；单父节点、无环 |
| `MEMBER_OF` | `status, tenantId` | 用户归属组织 |
| `HAS_ROLE` | `scopeOrgId, expiresAt` | 用户在组织域内角色 |
| `OWNS` | `tenantId` | 组织归属新车、二手车车源或拍卖 |
| `LEAD_ASSIGNEE` | `assignedAt, status` | 当前负责人可读取、跟进 Lead |
| `LEAD_MANAGER` | `organizationId, status` | 线索管理者可读取、分配 Lead |
| `AUCTIONED_AS` | `tenantId,status` | 二手车车源创建为拍卖 |

所有节点应有唯一 `externalId`，并建立 `(tenantId, externalId)` 复合唯一约束；边写入前验证端点属于同一租户。

## 6. 服务接口与可视化

- 图谱服务提供 `GET /organizations/graph`、`GET /relationships/graph`、`POST /permissions/preview` 和 `POST /relationships/impact-analysis`。
- 组织树页面使用 `organizations/tree`；权限关系图使用 `relationships/graph`，按节点类型、关系类型、组织范围和有效期筛选。
- 权限预览由 Casbin 给出 allow/deny、字段脱敏与匹配策略；Neo4j 只返回可解释的关系路径，例如“集团管理员 → 管理集团 → 下级门店 → 归属车辆”。
- 组织移动、角色变更、Lead 分配/成员状态变更均通过业务服务与权限中心的事件投影处理；图谱界面的编辑操作不得直接写 Neo4j。

## 7. 进入生产的门槛

- 首先落地关系投影、关系图、权限路径解释和影响分析；压测确认图查询不影响 IAM、竞价和门户读路径。
- 图谱同步的消费者需幂等，按关系版本更新；失败事件进入死信队列并支持从 MySQL 全量重建图。
- 生产使用 Neo4j 集群时采用独立读副本承接图展示和分析查询；写入仅由图谱同步服务执行。
