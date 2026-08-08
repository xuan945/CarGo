# 业务建模器与权限模块重构计划（移除 ReBAC）

> **状态：已确认，待实施**  
> **修改标记：`【2026-08 权限重构】`**  
> 本文是后续重构权限服务、组织服务及前端配置页的实施基线；与旧设计冲突时，以本文为准。

## 1. 重构目标

- RBAC 负责业务 API 入口的粗粒度允许/拒绝。
- ABAC 负责数据库表行级过滤和 DTO/VO 响应字段脱敏。
- 删除 ReBAC、关系元组授权推导、Neo4j 权限解释及 Lead 专用关系鉴权；Lead 改为 RBAC 加业务归属校验。
- 组织保留树形业务数据职责，不再保存角色策略或参与 ReBAC 授权推导。

```text
HTTP 请求 → JWT 认证 → RBAC API 鉴权 → ABAC SQL 行过滤 → DTO/VO → ABAC 列脱敏 → Response
```

## 2. 平台级业务建模器

仅平台超级管理员可访问和写入。

| 页面 | 数据模型与规则 |
| --- | --- |
| 平台角色 | 统一 `role` 表以 `scope_level=PLATFORM/TENANT` 区分层级。平台角色是不可编辑模板；租户角色独立创建、编辑、停用。 |
| 动作类型 | `permission_action` 只存 `READ`、`CREATE`、`UPDATE`、`PUBLISH`、`DELETE`、`ASSIGN`、`BID` 等动作；不存 `resource:action`。 |
| 资源类型 | `permission_resource` 只存资源编码、名称、所属服务、状态和说明；API 映射引用 `resource_type + action_code`。 |
| ABAC 实体/字段 | 只读扫描 `information_schema` 的表、字段、类型、主键、索引和注释；不读取业务数据。每个实体声明租户字段、组织字段和可选用户 ID 字段。平台可配置默认敏感字段及 `NONE`、`PARTIAL_MASK`、`FULL_MASK`。 |
| ABAC 控制组件 | 行级：本组织、本组织及下级、全租户、用户级。列级：内网、时间段、设备类型/浏览器。平台仅控制租户是否可见和可选。 |

用户级候选字段必须与用户 ID 类型兼容，例如 `owner_user_id`、`created_by`、`assignee_user_id`。`PARTIAL_MASK` 固定遮蔽中间约 70% 字符，首尾各保留约 15%；短文本至少首尾各保留一位。

内网由网关基于配置的内网 CIDR 生成可信网络区；设备/浏览器仅作辅助条件。时间段按租户 IANA 时区评估，未配置时使用 `Asia/Hong_Kong`。

## 3. 租户级权限配置器

| 页面 | 数据模型与规则 |
| --- | --- |
| 角色配置 | 只读同步组织树和成员关系。新增权限服务用户—组织—角色绑定：`tenant_id + user_id + organization_id + role_id`。旧 `organization_membership_role` 不迁移，切换后停止读取并清理。 |
| RBAC 策略 | 使用平台/租户角色、平台资源、平台动作生成策略行：`tenant_id + role_id + resource_type + action_code`。Casbin 仅做 API 入口鉴权。 |
| ABAC 权限包 | 新增权限包、行规则、列规则和包绑定表。包可绑定组织或用户；优先级固定为：用户直接包 > 当前组织向上最近组织包 > 无包。多个命中包不合并。 |
| 租户敏感字段 | 拉取平台开放实体/字段；租户可完全自主覆写平台默认，包括新增敏感字段、改为不遮蔽、部分遮蔽或全部遮蔽。 |

无 ABAC 包时，受保护管理数据默认拒绝；明确公开接口不进入 ABAC。

### 行级规则

| 范围 | SQL 条件 |
| --- | --- |
| 本组织 | 实体 `organization_id` 属于当前组织范围 |
| 本组织及下级 | 实体 `organization_id` 属于当前组织及全部下级组织集合 |
| 全租户 | 仅追加实体 `tenant_id = 当前租户` |
| 用户级 | 租户管理员从该表平台注册的候选用户字段中选择一个字段，并与当前 `user_id` 比较 |

用户级字段选择属于“ABAC 实体 + 权限包 + 行规则”的受控配置，运行时固定生成：

```sql
table.<selected_user_field> = currentUserId
```

所有受控查询先追加租户条件，再追加组织或用户条件。表、字段、别名或上下文无法安全解析时默认拒绝。

## 4. 运行时、迁移与验收

- 业务 API 完成认证后调用权限中心，传递用户、租户、当前组织、资源和动作，以 RBAC 决定入口是否允许。
- MyBatis-Plus `DataPermissionHandler` 或 MyBatis + JSqlParser 改写受控 `SELECT`、`UPDATE`、`DELETE` 的 ABAC 行条件。
- Jackson 在 DTO/VO 序列化阶段处理明文、部分掩码、全掩码或字段移除；敏感明文不得进入日志、缓存、异常或 MQ payload。
- 删除 ReBAC 关系模型、关系元组授权判断、Neo4j 权限投影和关系图权限解释。
- 删除旧 `resource:action` 目录模型、旧单快照 `tenant_abac_policy` 和已发布目录回滚发布能力。
- 验收覆盖：平台/租户边界、角色不可越权编辑、用户包覆盖组织包、最近组织包、四种行级范围、用户 ID 字段合法性、跨租户隔离、三种掩码、网络/时间/设备条件及成员停用解绑。

## 5. 修改位置索引

以下文档的顶部均加入 `【2026-08 权限重构】` 标记，表示旧内容待按本计划替换：

| 文档 | 待替换内容 |
| --- | --- |
| `docs/01-PRD.md` | 权限、业务建模器、Lead 权限描述 |
| `docs/02-FSD.md` | IAM、组织成员角色、RBAC/ABAC 执行链 |
| `docs/03-API.md` | 权限、角色、策略与建模器接口 |
| `docs/04-DATA-DICTIONARY.md` | 权限服务表、组织角色绑定、ABAC 表 |
| `docs/05-GRAPH-DATABASE.md` | ReBAC 与 Neo4j 权限用途 |
| `docs/06-FRONTEND-DEVELOPMENT.md` | 权限中心和前端鉴权展示 |
| `docs/08-PERMISSION-MATRIX.md` | 角色矩阵、动作与 Lead 权限 |
| `docs/09-BUSINESS-MODELER.md` | 目录对象、动作、扫描、关系模型 |
| `docs/10-PERMISSION-IMPLEMENTATION-DESIGN.md` | 旧 RBAC/ABAC/ReBAC 实施设计 |
