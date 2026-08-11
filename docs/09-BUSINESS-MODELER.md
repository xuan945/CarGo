# CarGo 业务建模器（当前实现）

> 更新时间：2026-08-11。仅平台超级管理员可访问 `/platform/business-modeler/**` 和 `/api/v1/modeler/**`。

## 1. 边界

业务建模器维护权限中心可识别的角色模板、动作、资源和 ABAC 元数据。它不是低代码平台，不创建业务表、字段、接口或页面，也不读取业务表内容。

当前模型通过 `GET/PUT /api/v1/modeler/catalog` 直接读取和保存，没有目录草稿、发布、回滚、API 映射或前端映射功能。

## 2. 页面和数据

| 页面 | 表/对象 | 当前字段 |
| --- | --- | --- |
| 平台角色模板 | `role(tenant_id IS NULL)` | code、name、description、scopeLevel、status |
| 动作类型 | `permission_action` | actionCode、name、description、status |
| 资源类型 | `permission_resource`、`permission_resource_action` | resourceType、ownerService、abacProtected、actionCodes、status |
| ABAC 实体字段 | `permission_abac_entity`、`permission_abac_field` | 表、主键、租户/组织字段、用户候选字段、行/列开放开关、字段掩码默认值 |
| ABAC 父子实体 | `permission_abac_entity_relation` | parentTable/Field、childTable/Field、status |
| ABAC 控制组件 | `permission_abac_capability` | 行能力与列条件是否启用 |

## 3. ABAC 能力

行能力为 `PARENT_ALL/PARENT_USER/SELF_ALL/SELF_USER/CHILD_ALL/CHILD_USER`。列条件为 `TRUSTED_NETWORK/TIME_RANGE/DEVICE_TYPE/BROWSER`。

实体分别配置 `rowRuleVisible` 和 `columnRuleVisible`。用户级行规则只能选择 `userFields` 中已登记字段。子实体若没有直接组织字段，可通过父子实体关系继承父表数据范围；当前每个 child table 只允许一条有效父关系。

## 4. 结构扫描

- `POST /modeler/schema-scans` 读取配置数据源的 `information_schema`，只返回表和字段元数据。
- 临时扫描结果保存在权限服务内存，服务重启后消失。
- 平台管理员确认后，保存到 `permission_schema_snapshot`、`permission_schema_snapshot_table` 和 `permission_schema_snapshot_field`，版本号递增。
- 表级配置独立控制是否向租户开放行规则和列规则；字段快照支持 `NO_MASKING/PARTIAL_MASKING/FULL_MASKING`。
- 快照只提供候选字段，不自动生成业务表、权限动作或接口。

## 5. 保存约束

- 动作编码和资源编码全局唯一，资源动作只能引用启用的动作。
- 资源、动作或关联被取消后，权限服务清理目录外的历史 `role_permission`。
- ABAC 实体必须登记安全的表名和字段名；运行时只接受目录中的字段。
- 删除仍被 ABAC 包引用的实体/字段应拒绝或先解除引用。
