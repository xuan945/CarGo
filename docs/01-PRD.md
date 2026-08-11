# CarGo 产品需求文档（当前实现基线）

> 更新时间：2026-08-11。本文只描述当前代码已经采用的产品逻辑；历史方案以代码和本文为准。

## 1. 产品定位

CarGo 是面向汽车集团和门店的多租户汽车展销平台，包括新车展示、二手车具体车源、线索管理、二手车拍卖 Demo、新车秒杀 Demo、组织成员管理，以及 RBAC + ABAC 权限配置。

一期不实现支付、保证金、企业竞买资格、电子合同、过户、物流或金融服务。二手车检测报告直接嵌入 `pre_owned_vehicle.inspection_report_json`，更新时覆盖，不维护独立报告或报告版本。

## 2. 账号与租户

- 后台用户使用 `/api/v1/auth/login` 登录，可通过 `/api/v1/auth/switch-tenant` 切换已加入租户。
- 外部买家账号独立保存在 `external_customer_account`，通过 `/api/v1/customer-auth/register`、`/login` 注册和登录。
- 平台超级管理员可创建租户和平台用户。创建租户时从已有平台账号中选择 `adminUserId`。
- 系统创建 `CLUSTER` 根组织、初始化 `TENANT_SUPER_ADMIN` 权限并把管理员挂载到根组织。
- 同一用户在一个租户内只能挂载一个组织；可先加入租户而暂不挂载组织。

## 3. 组织模型

```text
CLUSTER（集团根）→ REGION（区域）→ SUBSIDIARY（子公司）→ STORE（门店）→ GROUP（门店小组）
```

- `STORE` 必须选择 `NEW_CAR` 或 `PRE_OWNED`；其他层级不设置门店业务类型。
- 支持创建、修改、移动、停用、恢复和逻辑删除组织。
- 组织服务只维护组织树和成员挂载；角色与角色绑定由权限服务维护。

## 4. 车辆与线索

- 新车使用 `vehicle` 表，二手车使用 `pre_owned_vehicle` 表。
- 新车状态为 `DRAFT/PUBLISHED`；二手车另有内部 `AUCTIONING` 状态。下架会回到 `DRAFT`，草稿可删除。
- 车辆实体固定保存 `tenant_id` 与 `organization_id`，不保存 `owner_user_id`。
- `sales_lead.vehicle_type` 区分 `VEHICLE/PRE_OWNED_VEHICLE`，`vehicle_id` 逻辑指向对应车辆表。
- 线索联系方式当前以普通字符串保存，敏感展示由 ABAC 列规则在响应阶段处理。
- 负责人必须是目标组织有效成员且拥有 `sales_lead:ASSIGN`。

## 5. 拍卖与秒杀 Demo

- 只有已发布二手车可以创建拍卖；后台提供创建、修改、直接发布、下架和删除草稿。
- 外部买家登录后可竞价，无需保证金或资格预审。
- Redis Lua 原子校验竞价价格、版本、幂等键和延时规则；RabbitMQ/Outbox 异步持久化与广播。
- 同一二手车同一时间最多存在一个活动拍卖；`auction_settlement` 保存结拍结果。
- Controller 没有提交审核、审核或排期接口；代码保留的旧 schedule 方法仅为未暴露兼容代码。
- 新车秒杀使用 `flash_sale_campaign`、Redis Lua 原子库存和 RabbitMQ 异步 `flash_sale_order`。

## 6. 权限产品模型

- ReBAC 和 Neo4j 权限推导已移除。
- RBAC 负责资源动作；资源与动作独立建模，再组成 `resource_type + action_code`。
- 业务代码显式调用权限服务；没有 API—权限映射表。
- ABAC 行规则为 `parentMode/selfMode/childMode`，每个方向可选 `NONE/ALL/USER`。
- `USER` 模式必须选择已登记的用户关联字段，并与当前用户 ID 比较。
- ABAC 列条件支持受信网络、时间段、PC 设备和 Chromium 浏览器；不满足条件时按租户配置脱敏。
- 权限包绑定优先级：用户直接绑定 > 当前组织向上最近组织绑定 > 无包。
- 平台超级管理员维护平台角色、动作、资源、ABAC 实体字段、父子实体关系和能力；租户超级管理员维护租户角色、RBAC 策略、角色绑定、ABAC 包和敏感字段。

## 7. 非功能要求

- 多租户查询固定校验 `tenant_id`，不得信任客户端租户参数。
- 权限、ABAC 或内部服务调用失败时默认拒绝。
- 一般写操作使用乐观锁；竞价和秒杀使用 Redis Lua、幂等键、RabbitMQ 与 Outbox。
- 密码、JWT、内部令牌和连接凭据禁止回显或写日志。
