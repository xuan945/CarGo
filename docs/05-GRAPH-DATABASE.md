# 图数据库状态说明

> 更新时间：2026-08-11。

当前 CarGo 代码不使用 Neo4j，不使用 ReBAC，也没有 `relation_tuple` 或关系图授权服务。

组织树保存在 MySQL 的 `organization.parent_id/path`，成员归属保存在 `organization_user_membership`。RBAC 使用角色绑定和角色权限；ABAC 由组织祖先/后代集合、权限包和业务实体归属字段计算。

仓库中的 `GraphResourceChangedEvent` 仅为历史兼容事件类型，不代表当前存在图数据库投影。若未来重新引入图数据库，应作为只读分析投影单独立项，不能成为权限事实来源；当前产品、接口、部署和验收均不依赖 Neo4j。
