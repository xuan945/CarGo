# CarGo 功能规格说明书（当前实现基线）

> 更新时间：2026-08-11。运行时行为以当前 Controller、Service、Repository、数据库迁移和前端路由为准。

## 1. 服务职责

| 服务 | 当前职责 |
| --- | --- |
| `cargo-auth-service` | 后台账号、外部买家、JWT、刷新会话、租户切换 |
| `cargo-organization-service` | 租户、五级组织树、单组织成员挂载、用户目录 |
| `cargo-permission-service` | jCasbin RBAC、角色/绑定、业务建模器、ABAC、敏感字段、审计 |
| `cargo-vehicle-service` | 新车、二手车、内嵌检测报告 |
| `cargo-lead-service` | 线索、负责人、跟进和联系人脱敏 |
| `cargo-auction-service` | 拍卖、Redis Lua 竞价、WebSocket、结拍 |
| `cargo-flash-sale-service` | 秒杀活动、Redis 库存、RabbitMQ 异步订单 |

## 2. 权限执行链路

```text
HTTP/JWT
  → 业务服务显式调用 /internal/authorization/check（RBAC）
  → 组织服务返回当前组织、祖先、后代、租户组织集合
  → 权限服务 /internal/abac/resolve 解析最近 ABAC 包
  → Repository 使用 tenant_id + organizationIds + 可选用户字段生成受控 SQL
  → DTO/Response Mapper 按 fieldMasks 脱敏
```

- 当前没有 MyBatis-Plus/JSqlParser 全局 SQL 改写插件。
- RBAC 的 Casbin 域固定为租户级 `TENANT`；组织 ID 不参与 RBAC。
- 动作输入可为 `resource:action`，权限中心提取冒号后的动作并转为大写。
- Casbin 策略从 `tenant_role_binding`、`role_permission`、`role` 加载，不使用 `casbin_rule` 表。
- 没有 API—动作映射表；业务接口显式传入资源和动作。
- 权限/ABAC 解析失败、无包、范围为空或字段不安全时默认拒绝。

## 3. ABAC 行级规则

| 配置 | 含义 |
| --- | --- |
| `parentMode` | 当前用户位于数据组织父级时的数据可见性 |
| `selfMode` | 当前用户与数据同组织时的数据可见性 |
| `childMode` | 当前用户位于数据组织子级时的数据可见性 |
| `ownershipField` | `USER` 方向与当前用户 ID 比较的字段 |

每个方向为 `NONE/ALL/USER`。解析结果包括允许的 `organizationIds` 和其中需用户字段匹配的 `userRestrictedOrganizationIds`。子实体可通过 `permission_abac_entity_relation` 继承父实体 ABAC。

## 4. ABAC 列级规则

- 平台控制实体字段是否向租户开放；字段仍可带默认掩码，但不再保存独立 sensitive_flag。
- 租户保存一份当前敏感字段配置，策略为 `NONE/PARTIAL_MASK/FULL_MASK`。
- 权限包列条件包括 `trustedNetworkOnly`、多个时间段、`pcOnly`、`chromiumBrowserOnly`。
- 权限中心根据 ZeroTier/受信网络、租户时间和 User-Agent 返回掩码；业务响应 Mapper 执行掩码。

## 5. 业务建模器

平台超级管理员维护平台角色、动作、资源及资源动作关联、ABAC 实体字段、父子实体关系、ABAC 能力和数据库结构快照。`PUT /api/v1/modeler/catalog` 直接保存当前配置；没有草稿、发布、回滚、API 映射或前端映射工作流。

## 6. 组织与业务状态

- 组织层级严格为 `CLUSTER → REGION → SUBSIDIARY → STORE → GROUP`。
- 同租户用户只能有一条组织成员关系；角色绑定保存在权限服务。
- 新车使用 `DRAFT/PUBLISHED`；二手车还会在活动拍卖期间进入 `AUCTIONING`。下架回到 `DRAFT`，草稿可删除。
- 二手车报告以 JSON 覆盖，不产生报告版本。
- 线索联系人明文入库、响应脱敏。
- 拍卖后台采用创建、编辑、发布、下架、删除；调度器推进运行与结算。
- 秒杀采用 Redis 原子库存和 RabbitMQ 异步订单。

## 7. 高并发与异步

- Redis：拍卖热状态、Lua 竞价、秒杀库存/买家集合/幂等键。
- RabbitMQ：拍卖实时事件、秒杀订单、审计/Outbox 事件。
- MySQL：业务事实、权限配置、审计与 Outbox。
- Nginx：UAT 统一入口；业务服务支持水平扩展。
