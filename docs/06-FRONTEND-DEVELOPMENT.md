# CarGo 前端开发文档（当前实现）

> Vue 3 + Vite + JavaScript（不使用 TypeScript）+ Pinia + Vue Router + Element Plus。UI 使用接近 Codex 的克制、中性、信息密度适中的风格。

## 1. 应用域与路由

| 域 | 路由 | 页面 |
| --- | --- | --- |
| 门户 | `/`、`/vehicles`、`/pre-owned-vehicles`、`/leads/new`、`/auctions`、`/flash-sales` | 展厅、留资、拍卖、秒杀 |
| 认证 | `/login`、`/customer-login` | 后台账号、外部买家登录/注册 |
| 租户后台 | `/dealer/organizations` | 组织与成员 |
| 租户后台 | `/dealer/vehicles`、`/pre-owned-vehicles`、`/leads`、`/auctions`、`/flash-sales` | 业务管理 |
| 权限中心 | `/dealer/permissions/roles`、`/rbac`、`/abac`、`/sensitive-fields` | 角色绑定、RBAC、ABAC、敏感字段 |
| 平台 | `/platform/tenants` | 租户与用户 |
| 业务建模器 | `/platform/business-modeler/platform-roles`、`actions`、`resources`、`abac-entities`、`abac-relations`、`abac-capabilities` | 平台权限模型 |

## 2. 路由守卫

- `requiresAuth`：后台 JWT。
- `platformAdmin/platformOverviewOnly`：平台超级管理员和平台总览租户。
- `tenantAdmin/normalTenantOnly`：租户超级管理员和普通租户。
- `requiredPermissions`：调用 `/permissions/me/check`；前端隐藏仅改善体验，后端仍是安全边界。
- 用户选择的组织上下文由 Pinia organization store 维护并发送给业务请求。

## 3. 权限页面契约

- RBAC 页面从 `/permissions/catalog` 读取资源动作，只提交已存在组合。
- ABAC 包行规则使用 `parentMode/selfMode/childMode/ownershipField`。
- 敏感字段页保存租户当前配置，不维护多版本编辑历史。
- 业务建模器 `GET/PUT /modeler/catalog` 直接维护当前模型，不展示草稿、发布、回滚或 API 映射。
- 数据库扫描由用户主动触发，确认前结果只存在服务内存。

## 4. 业务页面约束

- 新车、二手车、拍卖和秒杀分别展示发布与下架按钮。
- 不展示车辆审核、拍卖提交审核、审核或独立排期操作。
- 二手车报告在车源编辑中覆盖保存，不建立报告版本页。
- 拍卖竞价和秒杀下单必须生成并发送幂等键。
- 线索手机号和联系人直接渲染服务端返回值；前端不得自行推断是否脱敏。

## 5. 开发规范

- API 统一集中在 `src/api/resources.js`，错误码转换集中在 `errorMessages.js`。
- 页面不得直连微服务、数据库、Redis 或 RabbitMQ，只访问网关。
- Token 不写日志；敏感字段不写本地持久化缓存。
- 修改路由、权限码或接口后同步更新 `docs/03-API.md` 与 `docs/07-DEVELOPMENT-PROGRESS.md`。
