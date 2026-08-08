# CarGo REST / WebSocket 接口文档（MVP）

> 【2026-08 权限重构】权限、角色、策略与业务建模器接口将在实施时按 [重构计划](11-PERMISSION-REFACTOR-PLAN.md) 重构；当前接口为旧基线。

> 权限执行模型、租户 ABAC 数据结构与实施边界见 [权限实施设计](10-PERMISSION-IMPLEMENTATION-DESIGN.md)。

## 权限与 ABAC（2026-08 修订）

所有权限管理接口都要求 `Authorization: Bearer <accessToken>`，且调用人必须是平台超级管理员或当前租户的 `TENANT_SUPER_ADMIN`。业务建模器 `/api/v1/modeler/**` 仍仅允许平台超级管理员。

### 获取/保存当前租户 ABAC 策略

`GET /api/v1/abac/policies`

`PUT /api/v1/abac/policies`

保存请求使用乐观锁 `version`。新租户传 `0`；返回冲突时刷新后再提交。服务端只接受业务建模器已发布的候选项：四种行级范围、网络环境、时间段；拒绝 SQL、脚本和未发布属性。

```json
{
  "version": 3,
  "selectedAttributes": [
    {"attributeKey": "resource.status", "operator": "EQ", "value": "PUBLISHED"}
  ],
  "rowPolicies": [
    {"roleId": 12, "resourceType": "vehicle", "action": "read", "scopeMode": "ORGANIZATION_AND_DESCENDANTS"}
  ],
  "columnPolicies": [
    {
      "roleId": 12,
      "resourceType": "vehicle",
      "fieldCode": "vehicle.cost_price",
      "maskStrategy": "PARTIAL_MASK",
      "conditions": [
        {"attributeKey": "environment.network", "operator": "IN", "value": ["CORPORATE_VPN"]},
        {"attributeKey": "environment.time", "operator": "WITHIN_TIME_RANGE", "value": "09:00-18:00"}
      ]
    }
  ]
}
```

`GET` 在无配置时返回 `version: 0` 与三个空数组。`PUT` 成功后返回新版本。常见错误：`403 PERMISSION_ADMIN_REQUIRED`、`409 VERSION_CONFLICT`、`400 ABAC_ROW_SCOPE_INVALID`、`400 ABAC_COLUMN_ATTRIBUTE_INVALID`。

## 1. 通用约定

- Base URL：`/api/v1`；所有 JSON 使用 `application/json`；时间为 ISO-8601 UTC。
- 需登录接口传 `Authorization: Bearer <JWT>`；管理端另传 `X-Organization-Id`。网关校验令牌，业务服务复核资源权限。
- 写操作传 `X-Request-Id`；竞价额外必须传 `Idempotency-Key`。
- 成功格式：`{"code":"SUCCESS","data":{},"requestId":"..."}`；失败格式：`{"code":"AUCTION_BID_TOO_LOW","message":"...","requestId":"..."}`。

| HTTP | 业务错误码 | 含义 |
| --- | --- | --- |
| 401 | `UNAUTHENTICATED` | 未登录或令牌无效 |
| 403 | `FORBIDDEN` / `POLICY_DENIED` | Casbin 授权或属性策略拒绝 |
| 409 | `VERSION_CONFLICT` / `DUPLICATE_REQUEST` | 并发版本冲突或重复请求 |
| 422 | `AUCTION_NOT_RUNNING` / `BID_TOO_LOW` | 业务校验不通过 |
| 429 | `RATE_LIMITED` | 达到限流阈值 |

## 2. 认证、组织和权限

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| POST | `/auth/register` | 匿名 | 创建账号并返回 access/refresh token；账号归属由服务端配置的默认租户决定 |
| POST | `/platform/tenants` | 仅平台超级管理员 | 创建租户、`GROUP` 根组织、租户管理员账号、`TENANT_SUPER_ADMIN` 角色及成员绑定；请求为 `tenantCode`、`tenantName`、`adminUsername`、`adminPassword`，响应绝不返回密码 |
| POST | `/auth/login` | 匿名 | 账号登录，返回 access/refresh token |
| POST | `/auth/refresh` | 刷新令牌 | 换取 access token |
| GET | `/organizations/tree` | `organization:read` | 返回当前可见组织树 |
| GET | `/organizations/graph` | `organization:read` | 返回可视化节点和边，支持 `relations` 筛选 |
| GET | `/relationships/graph` | `relationship:read` | 查询成员、角色、二手车报告共享和拍卖卖方归属关系图 |
| POST | `/organizations` | `organization:create` | 创建子公司/门店 |
| PATCH | `/organizations/{id}` | `organization:update` | 修改名称、类型或状态；需 `version`，类型和状态变更执行影响校验 |
| PATCH | `/organizations/{id}/parent` | `organization:move` | 调整父组织；禁止跨租户与形成环 |
| DELETE | `/organizations/{id}` | `organization:delete` | 逻辑删除叶子组织；存在有效成员或未清业务时返回冲突 |
| GET | `/organizations/{id}/memberships` | `member:read` | 分页查询该组织的用户成员关系及其组织内角色 |
| POST | `/organizations/{id}/memberships` | `member:create` | 创建已存在且启用的同租户用户成员关系，可同时分配角色 |
| PATCH | `/memberships/{id}/status` | `member:disable` | 将成员关系置为 `ACTIVE` 或 `INACTIVE`；停用即时撤销该组织访问 |
| DELETE | `/memberships/{id}` | `member:remove` | 移除成员关系并撤销其该组织角色和关系，不删除账号 |
| PUT | `/memberships/{id}/roles` | `role:assign` | 更新成员关系角色 |
| GET | `/roles` | `role:read` | 查询当前租户可用的平台内置与自定义角色 |
| POST | `/roles` | `role:create` | 创建当前租户自定义角色 |
| PATCH | `/roles/{id}` | `role:update` | 修改自定义角色名称、描述和数据范围；需 `version` |
| DELETE | `/roles/{id}` | `role:delete` | 删除未被成员引用的自定义角色；内置角色不可删除 |
| GET | `/permissions/catalog` | `permission:read` | 返回可配置资源、动作、属性条件和脱敏项 |
| GET | `/permissions/matrix` | `permission:read` | 返回角色权限矩阵与数据范围，用于可视化展示 |
| PUT | `/permissions/roles/{roleId}` | `permission:manage` | 以表单数据批量保存角色、动作和范围配置 |
| POST | `/permissions/preview` | `permission:read` | 模拟授权结果、匹配策略和字段脱敏，不写数据 |
| POST | `/relationships/impact-analysis` | `relationship:analyze` | 预览组织/角色/共享变更的受影响主体和资源 |
| GET | `/audits` | `audit:read` | 分页检索当前租户的平台审计记录，可按 action 筛选 |
| GET | `/modeler/catalog` | `permission:read` | 获取已发布资源目录；供权限配置页、服务启动校验和前端权限渲染使用 |
| POST | `/modeler/schema-scans` | `business_model:manage` | 扫描当前数据库表和字段，结果暂存内存并返回待保存的 `snapshotId` |
| GET | `/modeler/schema-scans?limit=50` | `business_model:manage` | 查询已确认保存的历史字段快照概要 |
| POST | `/modeler/schema-scans/{snapshotId}/confirm` | `business_model:manage` | 确认编辑后的字段敏感级别，保存字段快照 |
| GET | `/modeler/schema-scans/{snapshotId}` | `business_model:manage` | 查询临时扫描结果或已确认字段快照 |
| POST | `/modeler/drafts/{version}/publish` | `business_model:publish` | 原子发布通过校验的目录版本，并广播目录变更事件 |
| POST | `/modeler/drafts/{version}/discard` | `business_model:manage` | 废弃未发布草稿 |
| POST | `/policies/check` | 内部服务 | 输入资源和上下文，返回授权与脱敏结果 |
| GET | `/internal/users/{id}/existence` | 内部服务 | 仅供受信服务验证账号存在、租户归属和可加入组织状态 |
| POST | `/internal/sessions/revoke` | 内部服务 | 批量撤销用户 refresh session 并递增 access token 撤销版本 |
| POST | `/internal/roles/validate` | 内部服务 | 批量校验角色存在、启用且属于指定租户或平台内置范围 |
| POST | `/internal/authorization/check` | 内部服务 | 使用 jCasbin 校验用户、租户、组织、资源和动作上下文 |
| POST | `/internal/authorization/platform-super-admins/check` | 内部服务 | 仅返回账号是否位于配置的平台超级管理员集合 |
| POST | `/internal/users/tenant-admins` | 内部服务 | 为指定新租户创建首个 BCrypt 管理员账号，不返回密码或哈希 |
| POST | `/internal/roles/tenant-super-admin` | 内部服务 | 为指定新租户创建或返回不可删除的 `TENANT_SUPER_ADMIN` 角色 |

组织写接口请求体约定：`PATCH /organizations/{id}` 仅接受 `name`、`orgType`、`status` 和 `version`；`PATCH /organizations/{id}/parent` 接受 `parentId` 与 `version`。`DELETE /organizations/{id}` 仅逻辑删除，不接收强制删除参数。所有组织结构变更返回影响摘要（成员数、下级组织数、受影响资源数）并写入审计。

成员关系与角色接口约定：成员关系列表支持 `page`、`pageSize`、`status`；`POST /organizations/{id}/memberships` 接受 `userId` 和 `roleIds`，服务端必须调用内部账号验证而非相信客户端；成员关系状态仅允许 `ACTIVE/INACTIVE`。角色创建/修改接受 `code`、`name`、`description`、`scopeType`、`version`，其中 `code` 在租户内唯一且创建后不可变；角色的资源—动作—范围策略仍通过 `PUT /permissions/roles/{roleId}` 可视化保存。

内部账号验证响应示例（仅服务间 mTLS 或签名身份可调用）：

```json
{"code":"SUCCESS","data":{"userId":"u_100","tenantId":"t_1","exists":true,"joinable":true,"status":"ACTIVE"}}
```

`POST /policies/check` 请求：

```json
{"subjectId":"u_100","organizationId":"o_10","resourceType":"preowned","resourceId":"pv_1","action":"report:read","context":{"ip":"203.0.113.9","vpn":false,"resourceStatus":"PUBLISHED"}}
```

响应：

```json
{"code":"SUCCESS","data":{"decision":"allow","fieldMasks":["costPrice","phone"]}}
```

`POST /permissions/preview` 请求：

```json
{"userId":100,"organizationId":10,"resourceType":"vehicle","action":"vehicle:read"}
```

`POST /platform/tenants` 请求：

```json
{"tenantCode":"huanan-auto","tenantName":"华南汽车集团","adminUsername":"huanan.admin","adminPassword":"仅本次使用的初始密码"}
```

成功时返回租户、根组织、管理员账号和管理员角色的 ID；不返回管理员密码。租户编码必须为 2–64 位字母、数字、下划线或连字符，管理员账号必须为 3–64 位字母、数字、点、下划线或连字符。重复编码返回 `409 TENANT_CODE_EXISTS`。

响应包含 jCasbin 决策、有效角色、默认字段掩码和不暴露 matcher/Cypher 的解释路径：

```json
{"code":"SUCCESS","data":{"allowed":true,"reason":"ALLOWED","roleIds":[8],"fieldMasks":["vehicle.costPrice"],"explanationPath":["USER:100","HAS_ROLE:8","SCOPE:10","ALLOWS:vehicle:read"]}}
```

`GET /organizations/graph` 响应：

```json
{"code":"SUCCESS","data":{"nodes":[{"id":"o_1","type":"ORGANIZATION","label":"华南集团"}],"edges":[{"from":"o_1","to":"o_2","relation":"PARENT_OF"}]}}
```

## 3. 新车、二手车车源与线索

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/vehicles` | 公开/`vehicle:read` | 分页筛选已发布新车；管理端按权限扩展范围 |
| POST | `/vehicles` | `vehicle:create` | 新车门店创建新车草稿 |
| GET | `/vehicles/{id}` | 公开/`vehicle:read` | 返回新车详情 |
| PATCH | `/vehicles/{id}` | `vehicle:update` | 更新新车草稿或被允许字段，需 `version` |
| POST | `/vehicles/{id}/publish` | `vehicle:publish` | 发布或下架新车，需 `version` |
| GET | `/pre-owned-vehicles` | 公开/`preowned:read` | 分页筛选已发布二手车具体车源 |
| POST | `/pre-owned-vehicles` | `preowned:create` | 二手车门店创建具体车源草稿 |
| GET | `/pre-owned-vehicles/{id}` | 公开/`preowned:read` | 返回二手车详情及按策略展示的内嵌检测报告 |
| PATCH | `/pre-owned-vehicles/{id}` | `preowned:update` | 更新二手车车源字段，需 `version` |
| PUT | `/pre-owned-vehicles/{id}/inspection-report` | `preowned:update` | 直接覆盖该车源的内嵌检测报告 JSON，不创建独立报告实体或版本 |
| POST | `/pre-owned-vehicles/{id}/publish` | `preowned:publish` | 发布或下架二手车车源，需 `version` |
| POST | `/leads` | 匿名 | 新车询价或预约 |
| GET | `/leads?organizationId={id}` | `lead:read` | 分页查询组织线索；销售仅返回分配给自己的线索 |
| GET | `/leads/{id}` | `lead:read` | 查询线索详情；联系方式按负责人/管理员关系脱敏 |
| PATCH | `/leads/{id}/assignee` | `lead:assign` | 分配所属门店的启用成员，需 `version` |
| PATCH | `/leads/{id}` | `lead:follow` | 跟进线索状态与备注 |

创建车辆请求示例：

```json
{"vehicleType":"USED","brand":"Toyota","series":"Camry","model":"2.5G","vin":"LXXXXXXXXXXXX","listedPrice":128000,"mileageKm":48600,"firstRegistrationDate":"2022-03-01","organizationId":"o_store_1"}
```

## 4. 二手车拍卖与竞价 Demo

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/auctions` | 公开/`auction:read` | 拍卖大厅分页；传 `organizationId` 时进入卖方管理列表 |
| POST | `/auctions` | `auction:create` | 根据已发布二手车车源创建草稿拍卖 |
| PATCH | `/auctions/{id}` | `auction:update` | 编辑草稿拍卖，开始/结束时间随本接口保存 |
| POST | `/auctions/{id}/submit-review` | `auction:submit` | 提交审核 |
| GET | `/auctions/{id}` | 公开/`auction:read` | 返回公开拍卖状态；不返回其他竞拍用户身份、底价或成本 |
| POST | `/auctions/{id}/bids` | `auction:bid` + 已启用账号 | 提交竞价，要求幂等键；无需资格、保证金或企业认证 |
| POST | `/auctions/{id}/settle` | 内部/调度 | 到期结拍；接口幂等 |
| POST | `/auctions/{id}/confirm-result` | `auction:confirm` | 卖方确认成功/拒绝成交 |

创建拍卖请求：

```json
{"preOwnedVehicleId":"pv_1","startAt":"2026-08-01T10:00:00Z","endAt":"2026-08-01T11:00:00Z","startingPrice":100000,"reservePrice":108000,"minIncrement":1000,"extensionThresholdSeconds":60,"extensionSeconds":180}
```

竞价请求：

```json
{"amount":113000,"clientBidAt":"2026-08-01T10:52:30Z"}
```

竞价成功响应：

```json
{"code":"SUCCESS","data":{"bidNo":"B202608010001","auctionId":"a_1","amount":113000,"version":42,"endAt":"2026-08-01T11:00:00Z","leading":true}}
```

## 5. WebSocket

- 地址：`wss://<host>/ws/auctions`，浏览公开价格可匿名订阅；需要订阅非公开管理态拍卖时，通过 `Authorization: Bearer <token>` 或 `access_token` 查询参数携带 JWT，服务端校验 `auction:read`。出价仍必须走 HTTP 接口并携带 JWT。
- 客户端订阅：`{"type":"SUBSCRIBE","auctionId":"a_1"}`。
- 服务端广播：

```json
{"type":"BID_ACCEPTED","auctionId":"a_1","amount":113000,"version":42,"endAt":"2026-08-01T11:00:00Z","occurredAt":"2026-08-01T10:52:30.120Z"}
```

- 订阅成功后服务端先发送 `AUCTION_SNAPSHOT`；后续事件类型为 `AUCTION_STARTED`、`BID_ACCEPTED`、`AUCTION_EXTENDED`、`AUCTION_SETTLED`。客户端以 `version` 去重；断线重连后重新订阅即可获得权威快照，也可调用 `GET /auctions/{id}` 校验。
