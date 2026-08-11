# CarGo 权限矩阵（当前模型）

> 更新时间：2026-08-11。矩阵只表达 RBAC 动作；具体数据范围和字段展示由 ABAC 包决定。

## 1. 当前资源动作

| 资源 | 常用动作 |
| --- | --- |
| `organization` | CREATE、READ、UPDATE、MOVE、DELETE |
| `organization_user_membership` | CREATE、READ、UPDATE、DELETE |
| `role` | CREATE、READ、UPDATE、DELETE、ASSIGN |
| `vehicle` | CREATE、READ、UPDATE、PUBLISH、UNPUBLISH、DELETE |
| `pre_owned_vehicle` | CREATE、READ、UPDATE、PUBLISH、UNPUBLISH、DELETE |
| `sales_lead` | CREATE、READ、ASSIGN、FOLLOW |
| `auction` | CREATE、READ、UPDATE、PUBLISH、UNPUBLISH、DELETE、CONFIRM |
| `auction_bid` | BID、READ |
| `flash_sale` | CREATE、READ、UPDATE、PUBLISH、UNPUBLISH、DELETE |
| `flash_sale_order` | READ |
| `business_model` | MANAGE |
| `platform` | TENANT_CREATE |

最终可选组合以 `permission_resource_action` 当前数据为准；新增动作不会自动授予已有角色。

## 2. 角色原则

- `PLATFORM_SUPER_ADMIN`：平台总览、租户/用户、业务建模器；不向普通租户角色列表开放。
- `TENANT_SUPER_ADMIN`：当前租户的角色、绑定、RBAC、ABAC、敏感字段及全部已初始化业务动作。
- 其他平台模板或租户自定义角色：租户管理员按资源动作显式勾选，默认无新增权限。
- RBAC 不计算组织范围。角色即使拥有 READ，仍需 ABAC 包解析出非空数据范围。
- 角色绑定带 `organization_id` 用于管理和展示上下文；Casbin 决策域仍固定为租户级。

## 3. ABAC 叠加

- 行级：`parent/self/child = NONE/ALL/USER`。
- 列级：受信网络、时间段、PC、Chromium 环境条件。
- 包优先级：用户直接绑定 > 最近组织绑定 > 拒绝。
- ReBAC、Neo4j 和关系路径不参与任何授权。
