# CarGo API 文档（当前代码）

> 更新时间：2026-08-11。公开 Base URL 为 `/api/v1`，内部服务接口使用 `/internal`。所有响应使用统一 `ApiResponse`。

## 1. 认证

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/auth/login` | 后台账号登录 |
| POST | `/auth/refresh` | 刷新访问令牌 |
| POST | `/auth/switch-tenant` | 切换已加入租户 |
| POST | `/customer-auth/register` | 外部买家注册 |
| POST | `/customer-auth/login` | 外部买家登录 |

当前没有 `/auth/register` 后台公开注册接口。

## 2. 平台、组织与成员

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST/GET | `/platform/tenants` | 创建/查询租户；创建请求使用已有 `adminUserId` |
| POST/GET | `/platform/users` | 创建/查询平台用户 |
| GET | `/organizations/tree` | 组织树 |
| GET | `/organizations/my-contexts` | 当前用户组织上下文 |
| GET | `/organizations/users` | 当前可见租户用户 |
| GET | `/organizations/users/search` | 搜索租户用户 |
| POST | `/organizations/users/{userId}/tenant-membership` | 加入当前租户 |
| GET | `/organizations/{id}/lead-assignee-candidates` | 线索负责人候选人 |
| POST | `/organizations` | 创建组织 |
| PATCH | `/organizations/{id}` | 修改组织 |
| PATCH | `/organizations/{id}/parent` | 移动组织 |
| DELETE | `/organizations/{id}` | 逻辑删除组织 |
| GET | `/organizations/{id}/memberships` | 成员列表 |
| POST | `/organizations/{id}/memberships` | 新增成员 |
| POST | `/organizations/{id}/memberships/batch` | 批量新增成员 |
| PATCH | `/memberships/{id}/status` | 启用/停用成员 |
| DELETE | `/memberships/{id}` | 移除成员 |

## 3. 权限中心

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET/POST | `/roles` | 查询/创建租户角色 |
| PATCH/DELETE | `/roles/{roleId}` | 修改/删除租户角色 |
| GET/POST | `/role-bindings` | 查询/创建角色绑定 |
| GET | `/role-bindings/me` | 当前用户角色 |
| DELETE | `/role-bindings/{bindingId}` | 删除绑定 |
| POST | `/permissions/me/check` | 检查当前用户权限 |
| GET | `/permissions/catalog` | 资源动作目录 |
| GET/PUT | `/permissions/roles/{roleId}` | 查询/覆盖角色授权 |
| POST | `/permissions/lead-assignees` | 查询线索负责人候选 ID |
| GET | `/permissions/matrix` | 权限矩阵 |
| POST | `/permissions/preview` | 权限预览 |
| GET | `/audits` | 审计列表 |
| GET/POST | `/abac/packages` | 查询/保存权限包 |
| DELETE | `/abac/packages/{packageId}` | 删除权限包 |
| GET | `/abac/packages/schema-snapshots` | 快照概要 |
| GET | `/abac/packages/schema-snapshots/{snapshotId}` | 快照详情 |
| GET/PUT | `/abac/packages/sensitive-fields` | 查询/保存租户当前敏感字段 |
| POST | `/abac/packages/sensitive-fields/pull` | 拉取最新平台快照字段 |

ABAC 行规则：

```json
{"entityId":1,"parentMode":"ALL","selfMode":"ALL","childMode":"NONE","ownershipField":null}
```

## 4. 业务建模器

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET/POST | `/modeler/platform-roles` | 查询/创建平台角色 |
| PUT | `/modeler/platform-roles/{roleId}` | 修改平台角色 |
| GET/PUT | `/modeler/catalog` | 查询/直接保存完整模型 |
| POST | `/modeler/schema-scans` | 扫描数据库结构 |
| GET | `/modeler/schema-scans` | 已确认快照概要 |
| GET | `/modeler/schema-scans/{scanId}` | 临时扫描或快照详情 |
| POST | `/modeler/schema-scans/{scanId}/confirm` | 确认并保存新快照版本 |

当前没有目录草稿、发布、废弃、回滚、API 映射或前端映射接口。

## 5. 车辆和线索

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET/POST | `/vehicles` | 查询/创建新车 |
| GET/PATCH/DELETE | `/vehicles/{id}` | 详情/修改/删除草稿 |
| POST | `/vehicles/{id}/publish` | 发布 |
| POST | `/vehicles/{id}/unpublish` | 下架 |
| GET/POST | `/pre-owned-vehicles` | 查询/创建二手车 |
| GET/PATCH/DELETE | `/pre-owned-vehicles/{id}` | 详情/修改/删除草稿 |
| PUT | `/pre-owned-vehicles/{id}/inspection-report` | 覆盖检测报告 JSON |
| POST | `/pre-owned-vehicles/{id}/publish` | 发布 |
| POST | `/pre-owned-vehicles/{id}/unpublish` | 下架 |
| POST/GET | `/leads` | 创建/分页查询线索 |
| GET | `/leads/{leadId}` | 线索详情 |
| PATCH | `/leads/{leadId}/assignee` | 分配负责人 |
| PATCH | `/leads/{leadId}` | 跟进线索 |

## 6. 拍卖与秒杀

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST/GET | `/auctions` | 创建/查询拍卖 |
| GET/PATCH/DELETE | `/auctions/{auctionId}` | 详情/修改/删除草稿 |
| POST | `/auctions/{auctionId}/publish` | 直接发布 |
| POST | `/auctions/{auctionId}/unpublish` | 下架 |
| POST/GET | `/auctions/{auctionId}/bids` | 竞价/后台出价列表 |
| POST | `/auctions/{auctionId}/settle` | 内部令牌触发结拍 |
| POST | `/auctions/{auctionId}/confirm-result` | 确认结果 |
| POST/GET | `/flash-sales` | 创建/公开活动列表 |
| GET/PATCH/DELETE | `/flash-sales/{campaignId}` | 详情/修改/删除 |
| POST | `/flash-sales/{campaignId}/publish` | 发布 |
| POST | `/flash-sales/{campaignId}/unpublish` | 下架 |
| GET | `/flash-sales/management` | 后台活动列表 |
| GET | `/flash-sales/management/{campaignId}` | 后台详情 |
| POST/GET | `/flash-sales/{campaignId}/orders` | 秒杀下单/订单列表 |

拍卖 Controller 没有 `submit-review`、`review` 或 `schedule` API。竞价和秒杀下单必须携带幂等键。

## 7. 内部接口

- `/internal/authorization/check`：RBAC。
- `/internal/abac/resolve`：ABAC 包、组织集合和字段掩码。
- `/internal/organizations/users/{userId}/abac-context`：组织上下文。
- `/internal/vehicles/**`：车辆归属和状态。
- `/internal/users/**`、`/internal/sessions/revoke`：账号与会话。

内部接口必须携带受信内部令牌，失败时默认拒绝。
