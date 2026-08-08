# CarGo 后端表结构总览

> 来源：各服务 `src/main/resources/schema.sql` 与迁移脚本。本文按迁移执行后的最终表结构整理；字段“可空”以数据库定义为准。`PK`=主键，`UK`=唯一键，`FK`=外键。

## 目录

- [认证服务](#认证服务)
- [组织服务](#组织服务)
- [权限服务](#权限服务)
- [线索服务](#线索服务)
- [车辆服务](#车辆服务)
- [拍卖服务](#拍卖服务)

## 认证服务

### `user_account` — 用户账号

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 用户主键。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 所属租户 ID。 |
| `username` | VARCHAR(64) | 否 | — | 登录用户名；全表唯一。 |
| `password_hash` | VARCHAR(100) | 否 | — | BCrypt 密码哈希，绝不存明文。 |
| `status` | VARCHAR(20) | 否 | `ACTIVE` | 账号状态。 |
| `token_version` | BIGINT | 否 | `0` | JWT 撤销版本；递增后旧令牌失效。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |

约束：`PK(id)`，`UK(username)`。

### `user_refresh_session` — Refresh Token 服务端会话

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | CHAR(36) | 否 | — | 会话 UUID 主键。 |
| `user_id` | BIGINT UNSIGNED | 否 | — | 所属用户 ID，外键到 `user_account`。 |
| `token_id` | CHAR(36) | 否 | — | Refresh JWT 的 `jti`，不保存令牌明文。 |
| `expires_at` | DATETIME(3) | 否 | — | 会话/Refresh Token 到期时间。 |
| `revoked_at` | DATETIME(3) | 是 | `NULL` | 撤销时间；为空表示未撤销。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 会话创建时间。 |

约束：`PK(id)`，`UK(token_id)`，`FK(user_id → user_account.id)`；索引 `(user_id, revoked_at, expires_at)` 用于查询有效会话。

### `auth_audit_outbox` — 认证审计待投递事件

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 记录主键。 |
| `event_id` | VARCHAR(64) | 否 | — | 审计事件唯一 ID。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 事件所属租户。 |
| `actor_user_id` | BIGINT UNSIGNED | 是 | `NULL` | 操作人；系统事件可为空。 |
| `action` | VARCHAR(64) | 否 | — | 审计动作。 |
| `resource_type` | VARCHAR(32) | 否 | — | 被操作资源类型。 |
| `resource_id` | VARCHAR(128) | 是 | `NULL` | 被操作资源 ID。 |
| `request_id` | VARCHAR(64) | 是 | `NULL` | 请求链路 ID。 |
| `outcome` | VARCHAR(20) | 否 | `SUCCESS` | 操作结果。 |
| `status` | VARCHAR(20) | 否 | `NEW` | Outbox 投递状态。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 事件创建时间。 |
| `published_at` | DATETIME(3) | 是 | `NULL` | 成功投递时间。 |

约束：`PK(id)`，`UK(event_id)`；索引 `(status, created_at)` 用于轮询投递。

## 组织服务

### `tenant` — 租户

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 租户主键。 |
| `tenant_code` | VARCHAR(64) | 否 | — | 租户业务编码；全表唯一。 |
| `name` | VARCHAR(128) | 否 | — | 租户名称。 |
| `status` | VARCHAR(20) | 否 | `PENDING` | 租户状态。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |

约束：`PK(id)`，`UK(tenant_code)`。

### `organization` — 组织树节点

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 组织节点主键。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 所属租户 ID。 |
| `organization_id` | BIGINT UNSIGNED | 否 | — | ABAC 组织归属字段；当前节点通常等于自身 ID。 |
| `parent_id` | BIGINT UNSIGNED | 是 | `NULL` | 父组织 ID；顶级节点为空。 |
| `path` | VARCHAR(1024) | 否 | — | 物化路径，用于查询整棵子树。 |
| `org_type` | VARCHAR(20) | 否 | — | 组织类型。 |
| `store_business_type` | VARCHAR(20) | 是 | `NULL` | 门店业务类型。 |
| `name` | VARCHAR(128) | 否 | — | 组织名称；同父组织内唯一。 |
| `status` | VARCHAR(20) | 否 | `ACTIVE` | 组织状态。 |
| `version` | BIGINT | 否 | `0` | 乐观锁版本。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |

约束：`PK(id)`，`FK(parent_id → organization.id)`，`UK(tenant_id, parent_id, name)`；索引租户路径与 `(tenant_id, parent_id, status)`。

### `organization_user_membership` — 用户—组织成员关系

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 成员关系主键，不是用户主键。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 成员关系所属租户。 |
| `organization_id` | BIGINT UNSIGNED | 否 | — | 加入的组织 ID。 |
| `user_id` | BIGINT UNSIGNED | 否 | — | 用户账号 ID。 |
| `status` | VARCHAR(20) | 否 | `ACTIVE` | 成员关系状态。 |
| `joined_at` | DATETIME(3) | 否 | 当前时间 | 加入组织时间。 |
| `version` | BIGINT | 否 | `0` | 乐观锁版本。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |

约束：`PK(id)`，`FK(organization_id → organization.id)`，`UK(organization_id, user_id)`；索引 `(tenant_id, organization_id)`。

### `organization_membership_role` — 成员关系的角色关联

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `organization_membership_id` | BIGINT UNSIGNED | 否 | — | 用户—组织成员关系 ID。 |
| `role_id` | BIGINT UNSIGNED | 否 | — | 被授予的权限角色 ID。 |
| `organization_id` | BIGINT UNSIGNED | 否 | — | 角色生效的组织 ID。 |

约束：复合 `PK(organization_membership_id, role_id, organization_id)`；前两项中的成员关系和组织分别有外键约束。

### `outbox_event` — 组织领域事件待投递表

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 记录主键。 |
| `event_id` | VARCHAR(64) | 否 | — | 事件唯一 ID。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 事件所属租户。 |
| `event_type` | VARCHAR(64) | 否 | — | 事件类型/RabbitMQ 路由键。 |
| `aggregate_type` | VARCHAR(64) | 否 | — | 领域聚合类型。 |
| `aggregate_id` | BIGINT UNSIGNED | 否 | — | 领域聚合主键。 |
| `payload` | JSON | 否 | — | 事件业务载荷。 |
| `status` | VARCHAR(20) | 否 | `PENDING` | 投递状态。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 事件记录时间。 |
| `published_at` | DATETIME(3) | 是 | `NULL` | MQ 投递成功时间。 |

约束：`PK(id)`，`UK(event_id)`；索引 `(status, created_at)`。

## 权限服务

### `role` — 权限角色

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 角色主键。 |
| `tenant_id` | BIGINT UNSIGNED | 是 | `NULL` | 所属租户；为空表示平台级角色。 |
| `code` | VARCHAR(64) | 否 | — | 角色业务编码。 |
| `name` | VARCHAR(128) | 否 | — | 角色显示名称。 |
| `description` | VARCHAR(512) | 是 | `NULL` | 角色说明。 |
| `scope_type` | VARCHAR(20) | 否 | — | 角色作用域类型。 |
| `is_builtin` | TINYINT(1) | 否 | `0` | 是否系统内置角色。 |
| `status` | VARCHAR(20) | 否 | `ACTIVE` | 角色状态。 |
| `version` | BIGINT | 否 | `0` | 乐观锁版本。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |

约束：`PK(id)`，`UK(tenant_id, code)`。

### `casbin_rule` — Casbin 策略规则

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 规则主键。 |
| `tenant_id` | BIGINT UNSIGNED | 是 | `NULL` | 策略所属租户；为空表示通用策略。 |
| `ptype` | VARCHAR(16) | 否 | — | Casbin 规则类型，如 `p` 或 `g`。 |
| `v0` | VARCHAR(128) | 是 | `NULL` | Casbin 第 1 个规则值。 |
| `v1` | VARCHAR(128) | 是 | `NULL` | Casbin 第 2 个规则值。 |
| `v2` | VARCHAR(128) | 是 | `NULL` | Casbin 第 3 个规则值。 |
| `v3` | VARCHAR(256) | 是 | `NULL` | Casbin 第 4 个规则值。 |
| `v4` | VARCHAR(256) | 是 | `NULL` | Casbin 第 5 个规则值。 |
| `version` | BIGINT | 否 | `0` | 规则版本。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |

约束：`PK(id)`；索引 `(tenant_id, ptype, v0, v1, v2)` 用于授权加载。

### `relation_tuple` — 通用关系元组

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 关系记录主键。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 关系所属租户。 |
| `subject_type` | VARCHAR(32) | 否 | — | 主体类型，如 `USER`。 |
| `subject_id` | VARCHAR(128) | 否 | — | 主体 ID。 |
| `relation_code` | VARCHAR(64) | 否 | — | 关系代码，如 `HAS_ROLE`。 |
| `object_type` | VARCHAR(32) | 否 | — | 客体类型，如 `ROLE`、`LEAD`。 |
| `object_id` | VARCHAR(128) | 否 | — | 客体 ID。 |
| `context_id` | VARCHAR(128) | 是 | `NULL` | 关系上下文，如组织 ID。 |
| `source_event_id` | VARCHAR(64) | 否 | — | 产生该投影的源事件 ID。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |
| `deleted_at` | DATETIME(3) | 是 | `NULL` | 关系失效/逻辑删除时间。 |

约束：`PK(id)`，关系身份复合唯一键；索引 `(tenant_id, subject_type, subject_id, relation_code)`。

### `platform_audit_log` — 汇总平台审计日志

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 审计记录主键。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 所属租户。 |
| `actor_user_id` | BIGINT UNSIGNED | 是 | `NULL` | 操作用户。 |
| `source_service` | VARCHAR(64) | 否 | — | 事件来源服务。 |
| `action` | VARCHAR(128) | 否 | — | 审计动作。 |
| `resource_type` | VARCHAR(64) | 否 | — | 资源类型。 |
| `resource_id` | VARCHAR(128) | 是 | `NULL` | 资源 ID。 |
| `request_id` | VARCHAR(64) | 是 | `NULL` | 请求链路 ID。 |
| `outcome` | VARCHAR(20) | 否 | — | 操作结果。 |
| `event_id` | VARCHAR(64) | 否 | — | 源审计事件唯一 ID。 |
| `occurred_at` | DATETIME(3) | 否 | 当前时间 | 事件发生时间。 |

约束：`PK(id)`，`UK(event_id)`；索引租户时间和动作时间。

### `permission_catalog_release` — 权限目录版本发布记录

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 记录主键。 |
| `catalog_version` | BIGINT | 否 | — | 权限目录版本号。 |
| `status` | VARCHAR(20) | 否 | — | 草稿、已发布等版本状态。 |
| `snapshot_json` | JSON | 否 | — | 本版本完整目录快照。 |
| `validation_json` | JSON | 是 | `NULL` | 校验结果详情。 |
| `validated_at` | DATETIME(3) | 是 | `NULL` | 校验完成时间。 |
| `published_at` | DATETIME(3) | 是 | `NULL` | 发布完成时间。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |
| `updated_at` | DATETIME(3) | 否 | 当前时间 | 最近修改时间。 |

约束：`PK(id)`，`UK(catalog_version)`；索引 `(status, catalog_version)`。

### `permission_resource_model` — 权限资源目录

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 记录主键。 |
| `catalog_version` | BIGINT | 否 | — | 所属目录版本。 |
| `resource_type` | VARCHAR(64) | 否 | — | 资源代码，如 `lead`。 |
| `display_name` | VARCHAR(128) | 否 | — | 资源中文显示名称。 |
| `owner_service` | VARCHAR(64) | 否 | — | 资源所属微服务。 |
| `tenant_field` | VARCHAR(64) | 是 | `NULL` | 资源数据中的租户字段。 |
| `organization_field` | VARCHAR(64) | 是 | `NULL` | 资源数据中的组织字段。 |
| `primary_key_field` | VARCHAR(64) | 否 | — | 资源主键字段名。 |
| `status` | VARCHAR(20) | 否 | `ACTIVE` | 目录项状态。 |

约束：`PK(id)`，`UK(catalog_version, resource_type)`。

### `permission_action_model` — 权限动作目录

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 记录主键。 |
| `catalog_version` | BIGINT | 否 | — | 所属目录版本。 |
| `permission_code` | VARCHAR(128) | 否 | — | 权限码，如 `lead:read`。 |
| `resource_type` | VARCHAR(64) | 否 | — | 关联资源代码。 |
| `action` | VARCHAR(64) | 否 | — | 动作代码。 |
| `display_name` | VARCHAR(128) | 否 | — | 动作显示名称。 |
| `scope_modes` | JSON | 否 | — | 支持的数据范围模式。 |
| `supports_abac` | TINYINT(1) | 否 | `0` | 是否允许配置 ABAC。 |
| `risk_level` | VARCHAR(20) | 否 | `LOW` | 操作风险等级。 |
| `status` | VARCHAR(20) | 否 | `ACTIVE` | 目录项状态。 |

约束：`PK(id)`，`UK(catalog_version, permission_code)`，`UK(catalog_version, resource_type, action)`。

### `permission_field_model` — 可授权字段目录

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 记录主键。 |
| `catalog_version` | BIGINT | 否 | — | 所属目录版本。 |
| `field_code` | VARCHAR(128) | 否 | — | 权限字段代码。 |
| `resource_type` | VARCHAR(64) | 否 | — | 所属资源代码。 |
| `source_field` | VARCHAR(128) | 否 | — | 实际表/对象字段名。 |
| `data_type` | VARCHAR(32) | 否 | — | 字段数据类型。 |
| `sensitivity_level` | VARCHAR(20) | 否 | `PUBLIC` | 敏感级别。 |
| `supports_masking` | TINYINT(1) | 否 | `0` | 是否支持脱敏。 |
| `mask_strategies` | JSON | 是 | `NULL` | 可用脱敏策略。 |
| `supports_condition` | TINYINT(1) | 否 | `0` | 是否可用于 ABAC 条件。 |
| `status` | VARCHAR(20) | 否 | `ACTIVE` | 目录项状态。 |

约束：`PK(id)`，`UK(catalog_version, field_code)`。

### `permission_attribute_model` — ABAC 属性目录

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 记录主键。 |
| `catalog_version` | BIGINT | 否 | — | 所属目录版本。 |
| `attribute_key` | VARCHAR(128) | 否 | — | 属性代码。 |
| `display_name` | VARCHAR(128) | 否 | — | 属性显示名称。 |
| `source_type` | VARCHAR(32) | 否 | — | 属性来源类型。 |
| `data_type` | VARCHAR(32) | 否 | — | 属性数据类型。 |
| `allowed_operators` | JSON | 否 | — | 允许的比较运算符。 |
| `allowed_values` | JSON | 是 | `NULL` | 可选枚举值。 |
| `status` | VARCHAR(20) | 否 | `ACTIVE` | 目录项状态。 |

约束：`PK(id)`，`UK(catalog_version, attribute_key)`。

### `permission_relation_model` — ReBAC 关系类型目录

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 记录主键。 |
| `catalog_version` | BIGINT | 否 | — | 所属目录版本。 |
| `relation_code` | VARCHAR(64) | 否 | — | 关系代码。 |
| `subject_type` | VARCHAR(32) | 否 | — | 主体实体类型。 |
| `object_type` | VARCHAR(32) | 否 | — | 客体实体类型。 |
| `owner_service` | VARCHAR(64) | 否 | — | 关系事实来源服务。 |
| `context_type` | VARCHAR(32) | 是 | `NULL` | 可选上下文实体类型。 |
| `supports_expiry` | TINYINT(1) | 否 | `0` | 是否支持关系有效期。 |
| `revocation_mode` | VARCHAR(32) | 否 | — | 撤销方式。 |
| `projection_mode` | VARCHAR(32) | 否 | — | 关系投影方式。 |
| `status` | VARCHAR(20) | 否 | `ACTIVE` | 目录项状态。 |

约束：`PK(id)`，`UK(catalog_version, relation_code)`。

### `permission_api_mapping` — API 与权限动作映射

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 记录主键。 |
| `catalog_version` | BIGINT | 否 | — | 所属目录版本。 |
| `permission_code` | VARCHAR(128) | 否 | — | 对应权限码。 |
| `owner_service` | VARCHAR(64) | 否 | — | API 所属服务。 |
| `http_method` | VARCHAR(16) | 否 | — | HTTP 方法。 |
| `path_template` | VARCHAR(255) | 否 | — | API 路径模板。 |
| `resource_id_source` | VARCHAR(128) | 否 | — | 资源 ID 的提取来源。 |
| `status` | VARCHAR(20) | 否 | `ACTIVE` | 映射状态。 |

约束：`PK(id)`，`UK(catalog_version, http_method, path_template)`。

### `permission_frontend_mapping` — 前端元素与权限动作映射

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 记录主键。 |
| `catalog_version` | BIGINT | 否 | — | 所属目录版本。 |
| `permission_code` | VARCHAR(128) | 否 | — | 对应权限码。 |
| `app_domain` | VARCHAR(64) | 否 | — | 前端应用域。 |
| `route_path` | VARCHAR(255) | 否 | — | 前端路由。 |
| `component_key` | VARCHAR(128) | 是 | `NULL` | 页面组件标识。 |
| `element_key` | VARCHAR(128) | 是 | `NULL` | 按钮/元素标识。 |
| `status` | VARCHAR(20) | 否 | `ACTIVE` | 映射状态。 |

约束：`PK(id)`，路由、组件、元素组成复合唯一键。

### `permission_schema_scan` — 已确认的表字段快照

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 记录主键。 |
| `snapshot_id` | VARCHAR(64) | 否 | — | 已确认扫描快照编号。 |
| `table_name` | VARCHAR(128) | 否 | — | 表名。 |
| `field_name` | VARCHAR(128) | 否 | — | 字段名。 |
| `sensitivity_level` | VARCHAR(32) | 否 | `NO_MASKING` | `NO_MASKING`、`PARTIAL_MASKING` 或 `FULL_MASKING`。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |

约束：`PK(id)`，`UK(snapshot_id, table_name, field_name)`。扫描完成但尚未确认的结果只保存在服务内存中，不建数据源表或临时结果表。

### `permission_outbox_event` — 权限服务待投递事件

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 记录主键。 |
| `event_id` | VARCHAR(64) | 否 | — | 事件唯一 ID。 |
| `event_type` | VARCHAR(32) | 否 | — | 事件类型。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 所属租户。 |
| `actor_user_id` | BIGINT UNSIGNED | 是 | `NULL` | 操作用户。 |
| `action` | VARCHAR(128) | 是 | `NULL` | 操作动作。 |
| `resource_type` | VARCHAR(64) | 是 | `NULL` | 资源类型。 |
| `resource_id` | VARCHAR(128) | 是 | `NULL` | 资源 ID。 |
| `request_id` | VARCHAR(64) | 是 | `NULL` | 请求链路 ID。 |
| `outcome` | VARCHAR(20) | 是 | `NULL` | 操作结果。 |
| `catalog_version` | BIGINT | 是 | `NULL` | 关联权限目录版本。 |
| `status` | VARCHAR(20) | 否 | `NEW` | 投递状态。 |
| `retry_count` | INT | 否 | `0` | 已重试次数。 |
| `last_error` | VARCHAR(512) | 是 | `NULL` | 最近投递失败原因。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |
| `published_at` | DATETIME(3) | 是 | `NULL` | 投递成功时间。 |

约束：`PK(id)`，`UK(event_id)`；索引 `(status, created_at)`。

### `tenant_abac_policy` — 租户级 ABAC 策略快照

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 租户 ID，同时为主键。 |
| `selected_attributes_json` | JSON | 否 | — | 租户启用的属性配置。 |
| `row_policies_json` | JSON | 否 | — | 行级数据范围规则。 |
| `column_policies_json` | JSON | 否 | — | 列级访问/脱敏规则。 |
| `version` | BIGINT | 否 | `0` | 乐观锁版本。 |
| `created_by` | BIGINT UNSIGNED | 否 | — | 创建该策略的用户。 |
| `updated_by` | BIGINT UNSIGNED | 否 | — | 最后修改用户。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |
| `updated_at` | DATETIME(3) | 否 | 当前时间 | 最近修改时间。 |

约束：`PK(tenant_id)`，每个租户一份当前策略快照。

## 线索服务

### `sales_lead` — 销售线索

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 线索主键。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 所属租户。 |
| `organization_id` | BIGINT UNSIGNED | 否 | — | 所属组织/数据范围。 |
| `vehicle_id` | BIGINT UNSIGNED | 否 | — | 关联车辆 ID。 |
| `lead_type` | VARCHAR(20) | 否 | — | 线索类型。 |
| `contact_name_ciphertext` | VARBINARY(512) | 否 | — | 加密后的联系人姓名。 |
| `mobile_ciphertext` | VARBINARY(512) | 否 | — | 加密后的手机号。 |
| `mobile_hash` | CHAR(64) | 否 | — | 手机号哈希，用于安全检索/去重。 |
| `assignee_user_id` | BIGINT UNSIGNED | 是 | `NULL` | 当前跟进人；Lead ReBAC 的主要事实来源。 |
| `status` | VARCHAR(20) | 否 | `NEW` | 线索状态。 |
| `version` | BIGINT | 否 | `0` | 乐观锁版本。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |
| `updated_at` | DATETIME(3) | 否 | 当前时间 | 最近修改时间。 |

约束：`PK(id)`；索引组织状态、跟进人状态、手机号哈希。


### `lead_audit_log` — 线索审计日志

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 审计记录主键。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 所属租户。 |
| `actor_user_id` | BIGINT UNSIGNED | 否 | — | 操作用户。 |
| `lead_id` | BIGINT UNSIGNED | 否 | — | 被操作线索 ID。 |
| `action` | VARCHAR(32) | 否 | — | 操作动作。 |
| `request_id` | VARCHAR(64) | 否 | — | 请求链路 ID。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 记录时间。 |

约束：`PK(id)`；索引 `(tenant_id, lead_id, created_at)`。

### `lead_audit_outbox` — 线索审计待投递事件

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 记录主键。 |
| `event_id` | VARCHAR(64) | 否 | — | 审计事件唯一 ID。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 所属租户。 |
| `actor_user_id` | BIGINT UNSIGNED | 是 | `NULL` | 操作用户。 |
| `lead_id` | BIGINT UNSIGNED | 否 | — | 关联线索 ID。 |
| `action` | VARCHAR(32) | 否 | — | 审计动作。 |
| `request_id` | VARCHAR(64) | 是 | `NULL` | 请求链路 ID。 |
| `status` | VARCHAR(20) | 否 | `NEW` | 投递状态。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |
| `published_at` | DATETIME(3) | 是 | `NULL` | 投递成功时间。 |

约束：`PK(id)`，`UK(event_id)`；索引 `(status, created_at)`。

## 车辆服务

### `vehicle` — 普通车辆

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 车辆主键。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 所属租户。 |
| `organization_id` | BIGINT UNSIGNED | 否 | — | 所属组织。 |
| `brand` | VARCHAR(64) | 否 | — | 品牌。 |
| `series` | VARCHAR(64) | 否 | — | 车系。 |
| `model` | VARCHAR(128) | 否 | — | 车型。 |
| `listed_price` | DECIMAL(18,2) | 否 | — | 上架价格。 |
| `status` | VARCHAR(20) | 否 | `DRAFT` | 车辆状态。 |
| `version` | BIGINT | 否 | `0` | 乐观锁版本。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |
| `updated_at` | DATETIME(3) | 否 | 当前时间 | 最近修改时间。 |

约束：`PK(id)`；索引公开检索字段及 `(tenant_id, organization_id, status)`。

### `pre_owned_vehicle` — 二手车

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 二手车主键。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 所属租户。 |
| `organization_id` | BIGINT UNSIGNED | 否 | — | 所属组织。 |
| `brand` | VARCHAR(64) | 否 | — | 品牌。 |
| `series` | VARCHAR(64) | 否 | — | 车系。 |
| `model` | VARCHAR(128) | 否 | — | 车型。 |
| `vin` | VARCHAR(256) | 否 | — | 车辆识别码。 |
| `vin_hash` | CHAR(64) | 否 | — | VIN 哈希，用于唯一性校验。 |
| `first_registration_date` | DATE | 是 | `NULL` | 首次上牌日期。 |
| `mileage_km` | INT | 是 | `NULL` | 行驶里程（公里）。 |
| `transfer_count` | INT | 否 | `0` | 过户次数。 |
| `condition_summary` | VARCHAR(1024) | 是 | `NULL` | 车况摘要。 |
| `listed_price` | DECIMAL(18,2) | 否 | — | 挂牌价格。 |
| `acquisition_cost` | DECIMAL(18,2) | 是 | `NULL` | 收购成本，敏感经营字段。 |
| `inspection_report_json` | JSON | 是 | `NULL` | 检测报告内容。 |
| `status` | VARCHAR(20) | 否 | `DRAFT` | 二手车状态。 |
| `version` | BIGINT | 否 | `0` | 乐观锁版本。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |
| `updated_at` | DATETIME(3) | 否 | 当前时间 | 最近修改时间。 |

约束：`PK(id)`，`UK(vin_hash)`；索引公开检索字段及 `(tenant_id, organization_id, status)`。


### `vehicle_audit_log` — 车辆审计日志

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 审计记录主键。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 所属租户。 |
| `actor_user_id` | BIGINT UNSIGNED | 否 | — | 操作用户。 |
| `resource_type` | VARCHAR(32) | 否 | — | 资源类型，如车辆/二手车。 |
| `resource_id` | BIGINT UNSIGNED | 否 | — | 资源 ID。 |
| `action` | VARCHAR(64) | 否 | — | 审计动作。 |
| `before_json` | JSON | 是 | `NULL` | 变更前数据快照。 |
| `after_json` | JSON | 是 | `NULL` | 变更后数据快照。 |
| `request_id` | VARCHAR(64) | 否 | — | 请求链路 ID。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 记录时间。 |

约束：`PK(id)`；索引 `(tenant_id, resource_type, resource_id, created_at)`。

### `vehicle_audit_outbox` — 车辆审计待投递事件

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 记录主键。 |
| `event_id` | VARCHAR(64) | 否 | — | 事件唯一 ID。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 所属租户。 |
| `actor_user_id` | BIGINT UNSIGNED | 是 | `NULL` | 操作用户。 |
| `resource_type` | VARCHAR(32) | 否 | — | 资源类型。 |
| `resource_id` | BIGINT UNSIGNED | 否 | — | 资源 ID。 |
| `action` | VARCHAR(64) | 否 | — | 审计动作。 |
| `request_id` | VARCHAR(64) | 是 | `NULL` | 请求链路 ID。 |
| `status` | VARCHAR(20) | 否 | `NEW` | 投递状态。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |
| `published_at` | DATETIME(3) | 是 | `NULL` | 投递成功时间。 |

约束：`PK(id)`，`UK(event_id)`；索引 `(status, created_at)`。

## 拍卖服务

### `auction` — 拍卖主单

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 拍卖主键。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 所属租户。 |
| `organization_id` | BIGINT UNSIGNED | 否 | — | 所属组织。 |
| `pre_owned_vehicle_id` | BIGINT UNSIGNED | 否 | — | 参与拍卖的二手车 ID。 |
| `auction_no` | VARCHAR(64) | 否 | — | 拍卖单号；全表唯一。 |
| `auction_type` | VARCHAR(20) | 否 | `ENGLISH` | 拍卖类型。 |
| `starting_price` | DECIMAL(18,2) | 否 | — | 起拍价。 |
| `reserve_price` | DECIMAL(18,2) | 否 | — | 保留价。 |
| `min_increment` | DECIMAL(18,2) | 否 | — | 最小加价幅度。 |
| `start_at` | DATETIME(3) | 否 | — | 开拍时间。 |
| `end_at` | DATETIME(3) | 否 | — | 结束时间。 |
| `extension_threshold_sec` | INT | 否 | — | 临近结束触发延时的阈值秒数。 |
| `extension_sec` | INT | 否 | — | 每次触发延长的秒数。 |
| `current_price` | DECIMAL(18,2) | 否 | — | 当前最高价。 |
| `current_bidder_id` | BIGINT UNSIGNED | 是 | `NULL` | 当前最高出价人。 |
| `status` | VARCHAR(20) | 否 | `DRAFT` | 拍卖状态。 |
| `bid_version` | BIGINT | 否 | `0` | 出价并发控制版本。 |
| `version` | BIGINT | 否 | `0` | 主单乐观锁版本。 |
| `created_by` | BIGINT UNSIGNED | 否 | — | 创建人。 |
| `submitted_by` | BIGINT UNSIGNED | 是 | `NULL` | 提交审核人。 |
| `scheduled_by` | BIGINT UNSIGNED | 是 | `NULL` | 排期操作人。 |
| `created_at` | DATETIME(3) | 否 | 当前时间 | 创建时间。 |
| `updated_at` | DATETIME(3) | 否 | 当前时间 | 最近修改时间。 |
| `active_vehicle_id` | BIGINT UNSIGNED（生成列） | 是 | 计算生成 | 在排期/进行/结算状态下返回二手车 ID，用于限制同车并行拍卖。 |

约束：`PK(id)`，`UK(auction_no)`，`UK(active_vehicle_id)`；索引组织状态和结束时间。

### `auction_bid` — 拍卖出价记录

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 出价记录主键。 |
| `auction_id` | BIGINT UNSIGNED | 否 | — | 所属拍卖 ID。 |
| `bid_no` | VARCHAR(64) | 否 | — | 出价单号；全表唯一。 |
| `user_id` | BIGINT UNSIGNED | 否 | — | 出价用户。 |
| `amount` | DECIMAL(18,2) | 否 | — | 出价金额。 |
| `bid_version` | BIGINT | 否 | — | 对应拍卖出价版本。 |
| `idempotency_key` | VARCHAR(128) | 否 | — | 客户端幂等键。 |
| `accepted_at` | DATETIME(3) | 否 | — | 出价被接受时间。 |

约束：`PK(id)`，`UK(bid_no)`，`UK(auction_id, user_id, idempotency_key)`，`UK(auction_id, bid_version)`；索引 `(auction_id, accepted_at)`。

### `auction_settlement` — 拍卖结算结果

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 结算记录主键。 |
| `auction_id` | BIGINT UNSIGNED | 否 | — | 所属拍卖 ID。 |
| `winner_user_id` | BIGINT UNSIGNED | 是 | `NULL` | 成交买家；流拍可为空。 |
| `winning_amount` | DECIMAL(18,2) | 是 | `NULL` | 成交金额；流拍可为空。 |
| `result` | VARCHAR(20) | 否 | — | 结算结果。 |
| `settled_at` | DATETIME(3) | 否 | — | 结算完成时间。 |
| `confirmed_at` | DATETIME(3) | 是 | `NULL` | 结果确认时间。 |

约束：`PK(id)`，`UK(auction_id)`，即每场拍卖最多一条结算记录。

### `auction_audit_log` — 拍卖审计日志

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 审计记录主键。 |
| `tenant_id` | BIGINT UNSIGNED | 否 | — | 所属租户。 |
| `organization_id` | BIGINT UNSIGNED | 否 | — | 所属组织。 |
| `actor_user_id` | BIGINT UNSIGNED | 是 | `NULL` | 操作用户。 |
| `auction_id` | BIGINT UNSIGNED | 否 | — | 被操作拍卖 ID。 |
| `action` | VARCHAR(32) | 否 | — | 审计动作。 |
| `request_id` | VARCHAR(64) | 否 | — | 请求链路 ID。 |
| `before_json` | JSON | 是 | `NULL` | 变更前快照。 |
| `after_json` | JSON | 是 | `NULL` | 变更后快照。 |
| `occurred_at` | DATETIME(3) | 否 | 当前时间 | 事件发生时间。 |

约束：`PK(id)`；索引 `(tenant_id, auction_id, occurred_at)`。

### `auction_outbox_event` — 拍卖领域事件待投递表

| 字段 | 类型 | 可空 | 默认值 | 注释 |
|---|---|---|---|---|
| `id` | BIGINT UNSIGNED | 否 | 自增 | 记录主键。 |
| `event_id` | VARCHAR(64) | 否 | — | 事件唯一 ID。 |
| `aggregate_id` | BIGINT UNSIGNED | 否 | — | 拍卖聚合 ID。 |
| `event_type` | VARCHAR(64) | 否 | — | 领域事件类型。 |
| `payload_json` | JSON | 否 | — | 事件载荷。 |
| `status` | VARCHAR(20) | 否 | `NEW` | 投递状态。 |
| `retry_count` | INT | 否 | `0` | 已重试次数。 |
| `occurred_at` | DATETIME(3) | 否 | 当前时间 | 事件发生时间。 |
| `published_at` | DATETIME(3) | 是 | `NULL` | 投递成功时间。 |

约束：`PK(id)`，`UK(event_id)`；索引 `(status, occurred_at)`。
