# CarGo 内置角色与权限矩阵（MVP）

> 【2026-08 权限重构】本矩阵中的 `resource:action`、ReBAC 关系和组织内角色绑定将在重构中废弃；后续矩阵以 [重构计划](11-PERMISSION-REFACTOR-PLAN.md) 为准。

## 1. 授权基线

- 权限点采用 `资源:动作`；角色提供基础 RBAC，组织层级、资源归属和分配关系由 ReBAC 限定范围，账号状态、资源状态、时间窗与限流由 ABAC 追加约束。
- `PLATFORM_SUPER_ADMIN` 是唯一全局完全访问角色，包含所有租户的业务与敏感字段访问。其他角色一律遵守租户隔离和最小可见原则。
- 组织角色的数据范围按层级继承：集团管理员为所属集团及全部下级；子公司管理员为所属子公司及全部下级；门店管理员、销售、评估师和拍卖专员仅限其被授予的门店。任何角色均不得跨租户。
- 车辆发布允许拥有发布动作的人员在其 ABAC 数据范围内操作；新车和二手车不再有提交审核、审核或报告分享动作。
- 注册账号自动获得 `REGISTERED_USER` 的公共拍卖查看和出价能力；该角色不需要组织成员关系，也不可管理任何后台资源。

## 2. 角色权限

| 角色代码 | 角色 | 默认数据范围 | 允许的主要权限点 | 明确禁止/限制 |
| --- | --- | --- | --- | --- |
| `PLATFORM_SUPER_ADMIN` | 平台超级管理员 | 平台配置范围 | 创建租户及首个租户管理员、业务建模器、全局角色与策略、权限目录、审计检索 | 租户开通身份仅以权限中心配置的账号集合判定，不可由普通策略授予；所有操作强审计 |
| `GROUP_ADMIN` | 集团管理员 | 本集团及所有下级 | `organization:*`、`member:*`、`role:read/create/update/delete/assign`、本范围 `vehicle:*`、`preowned:*`、`lead:*`、`auction:*`、`audit:read`、`cost:read` | 权限管理仅租户超级管理员/平台超级管理员可访问；不得授予平台角色 |
| `SUBSIDIARY_ADMIN` | 子公司管理员 | 所属子公司及所有下级 | `organization:read/create/update/move`、`member:*`、`role:read/assign`、本范围 `vehicle:*`、`preowned:*`、`lead:*`、`auction:*`、`audit:read`、`cost:read` | 不可删除/移动子公司自身、不可维护角色策略或集团级组织；不得审核本人对象 |
| `NEW_CAR_STORE_ADMIN` | 新车门店管理员 | 所属新车门店 | `organization:read`、`member:read/create/disable/remove`、`role:read/assign`、`vehicle:read/create/update/publish`、`lead:read/assign/follow`、门店审计读取 | 不可访问 `preowned:*`、`auction:*`、角色策略或成本 |
| `PRE_OWNED_STORE_ADMIN` | 二手车门店管理员 | 所属二手车门店 | `organization:read`、`member:read/create/disable/remove`、`role:read/assign`、`preowned:read/create/update/publish`、`auction:read/create/update/submit/review/confirm`、`cost:read`、门店审计读取 | 不可访问新车线索和 `vehicle:*` 管理 |
| `SALES` | 销售 | 所属新车门店；线索仅本人被分配关系 | `vehicle:read`、`lead:read/follow`、预约处理、个人工作台 | 无车辆写入/发布、无二手车、报告、拍卖、成本或完整非本人线索联系方式 |
| `APPRAISER` | 评估师 | 所属二手车门店 | `preowned:read`、`preowned:report:read/update`、个人工作台 | 无车源价格/状态编辑、发布、拍卖、成本、角色或成员管理 |
| `AUCTION_SPECIALIST` | 拍卖专员 | 所属二手车门店 | `preowned:read`、`auction:read/create/update/submit/confirm`、拍卖工作台 | 无车源/报告编辑、审核、成本、成员/角色管理；开始/结束时间在创建或编辑拍卖时设置 |
| `REGISTERED_USER` | 注册竞拍用户 | 所有公开资源 | `auction:read`、`auction:bid`、本人出价历史读取 | 账号必须 `ACTIVE`；只能在 `RUNNING` 时间窗竞价；不得竞拍自身所属组织发布的标的；无后台管理权限 |

## 3. 资源动作与动态约束

| 资源域 | RBAC 动作 | ReBAC 范围规则 | ABAC 必要条件 |
| --- | --- | --- | --- |
| 组织/成员/角色 | `organization:*`、`member:*`、`role:*`、`permission:*` | 调用人必须是目标组织或其祖先组织的已启用成员；角色授予不得超出调用人可管理范围 | 组织与成员均为 `ACTIVE`；移动无环、同租户；版本一致 |
| 新车 | `vehicle:read/create/update/publish` | 资源归属新车门店；销售仅可读其门店已授权车型 | 门店类型为 `NEW_CAR`；状态机合法 |
| 二手车与内嵌报告 | `preowned:*`、`preowned:report:read/update` | 资源归属二手车门店 | 门店类型为 `PRE_OWNED`；报告覆盖写审计；成本/VIN按字段策略脱敏 |
| 线索 | `lead:read/assign/follow` | 销售必须是线索当前负责人；管理员为归属组织或祖先管理员 | 联系方式只对负责人和授权管理者完整显示 |
| 拍卖 | `auction:read/create/update/submit/review/confirm/bid` | 管理动作限二手车门店归属链；注册用户与卖方组织无成员关系才能竞拍 | 开始/结束时间随创建/编辑保存；拍卖状态/时间窗合法；账号启用；用户/IP/拍卖维度限流；出价额和幂等键有效 |

## 4. 初始化与可视化配置边界

- 上表是首期内置角色的初始 Casbin 策略。集团管理员可为本租户创建自定义角色并配置已有权限目录，但不能创建跨租户规则、提升到平台动作或突破组织层级上限。
- 门店管理员只能给本门店成员分配允许的操作角色；不能创建角色、修改权限矩阵或授予高于自身范围的角色。
- `REGISTERED_USER` 为系统派生角色：认证服务验证账号为 `ACTIVE` 后在竞价服务快照中生效，不写入 `organization_user_membership` 或租户角色表。
- 所有策略修改写入审计并发布 `policy.changed`；二手车门店成员变化和账号停用发布事件，立即刷新竞价 Redis 快照。
