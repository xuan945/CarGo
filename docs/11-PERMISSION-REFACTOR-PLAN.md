# 权限重构实施记录（已落地基线）

> 2026-08-11：原“业务建模器与权限模块重构计划（移除 ReBAC）”已进入代码实现。当前运行时契约以 [权限实现设计](10-PERMISSION-IMPLEMENTATION-DESIGN.md) 为准。

## 已落地

- 移除 ReBAC、Neo4j、关系元组和关系路径授权。
- 资源、动作独立存储，通过 `permission_resource_action` 组合。
- 角色及角色绑定归权限服务；组织服务只维护组织树和成员。
- jCasbin 从 `tenant_role_binding + role_permission` 加载策略，RBAC 不计算组织范围。
- ABAC 使用权限包、三方向行规则、租户敏感字段和环境列条件。
- 增加 ABAC 父子实体关系，支持子实体继承父实体数据范围。
- 平台业务建模器拆分平台角色、动作、资源、实体字段、父子实体和能力页面。
- 租户权限中心拆分角色绑定、RBAC、ABAC 包和敏感字段页面。

## 与原计划不同的最终实现

- 没有 MyBatis-Plus/JSqlParser 全局插件；各业务 Repository 显式应用解析后的范围。
- 没有 Jackson 全局 Serializer；各业务 Response Mapper 显式执行字段掩码。
- 没有 API—权限映射表；业务代码显式调用权限检查。
- 没有模型草稿、发布或回滚；`PUT /modeler/catalog` 直接保存当前配置。
- 行级不再使用四种 scope，而是数据行视角的父/本层/子三方向 `NONE/ALL/USER`。

## 后续验收

- 验证所有受控 Repository 均固定带租户条件并正确处理空范围。
- 验证三方向 USER 只约束对应组织子集。
- 验证用户包优先于最近组织包，成员移动后即时重新解析。
- 验证字段掩码在车辆、线索和拍卖响应中一致。
- 清理拍卖服务中未暴露的旧审核/排期兼容方法和状态，作为单独代码任务处理。
