# 后端表结构索引

> 更新时间：2026-08-11。旧版逐字段设计已被实际迁移取代。

当前权威来源：

1. 各微服务 `src/main/resources/schema.sql`。
2. 各微服务 `src/main/resources/migration/*.sql`，按版本顺序执行。
3. [数据字典](04-DATA-DICTIONARY.md) 对最终有效表的汇总。
4. [ER 图](13-DATABASE-ER-DIAGRAM.md) 对物理与逻辑关系的展示。

特别注意：权限服务 V7 已删除 ReBAC、API 映射、旧目录模型、`casbin_rule` 和 `relation_tuple`；后续迁移创建当前 RBAC/ABAC 表。车辆服务 V7 移除了新车和二手车的 `owner_user_id`。线索服务 V4 将联系人改为普通字符串存储。组织服务 V8 限制一个用户在一个租户只能挂载一个组织，V9 将根节点改为 `CLUSTER` 并增加门店 `GROUP` 层级。
