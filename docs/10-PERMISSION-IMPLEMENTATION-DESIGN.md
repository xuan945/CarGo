# CarGo 权限实现设计（当前代码）

> 更新时间：2026-08-11。ReBAC、Neo4j、API 映射表、`casbin_rule` 和自动 SQL 改写均不属于当前实现。

## 1. RBAC

- `role` 保存平台或租户角色，`tenant_role_binding` 保存用户—组织—角色绑定，`role_permission` 保存租户角色的资源动作。
- jCasbin 适配器从上述表加载 `g` 与 `p` 策略；请求域固定为租户级 `TENANT`。
- 业务服务显式调用 `/internal/authorization/check`。输入动作可为 `resource:action`，权限中心使用冒号后的大写动作。
- 平台超级管理员还受部署配置中的用户 ID 白名单保护。
- 没有匹配策略、调用异常或目录项失效时默认拒绝。

## 2. ABAC 包解析

绑定优先级：

```text
USER 直接绑定 → 当前组织向根方向最近的 ORGANIZATION 绑定 → 无包（拒绝）
```

行规则按数据行角度保存 `parentMode/selfMode/childMode`，值为 `NONE/ALL/USER`。权限服务结合组织服务提供的当前、祖先、后代和全租户组织集合，返回：

- `organizationIds`：业务 SQL 可查询的数据组织。
- `userRestrictedOrganizationIds`：需额外满足 `ownershipField = currentUserId` 的组织。
- `parentRelation`：子实体需要继承父实体范围时的关联关系。

当前不是 MyBatis 插件自动注入。车辆、线索、拍卖和秒杀服务分别在 Repository 查询参数中显式使用解析结果。

## 3. 列级脱敏

- 租户通过 `tenant_sensitive_snapshot/field` 保存唯一当前敏感字段配置。
- 权限包通过 `abac_column_policy` 保存实体环境条件。
- 权限中心按受信网络、租户时间、PC 和 Chromium 环境计算字段掩码。
- 各业务服务的响应 Mapper 执行 `PARTIAL_MASK/FULL_MASK`；数据库数据不修改。

## 4. 管理边界

- 平台超级管理员：平台角色、动作、资源、资源动作、ABAC 实体字段、父子实体、能力和结构快照。
- 租户超级管理员：租户角色、角色绑定、角色资源动作、ABAC 包与绑定、本租户敏感字段。
- 组织服务不保存角色；成员删除或迁移时通过权限服务清理/投影角色绑定。

## 5. 安全与缓存

- 内部权限和 ABAC 接口要求 `X-Internal-Token`。
- 解析结果和 Casbin 策略可缓存，但角色、目录、权限包变更后必须失效。
- SQL 表名、字段名只能来自平台注册目录，禁止客户端提交任意标识符。
- 租户条件始终存在；解析错误和空范围禁止退化为无条件查询。
