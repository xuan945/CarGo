# CarGo 数据字典与表结构（当前迁移结果）

> 更新时间：2026-08-11。以各服务 `schema.sql` 加顺序执行的 migration 为准。微服务之间只建立逻辑关联，不建立跨库外键。

## 1. 认证库

| 表 | 关键字段 | 说明 |
| --- | --- | --- |
| `user_account` | id、username、full_name、password_hash、status、token_version | 后台账号 |
| `user_tenant_membership` | user_id、tenant_id、status | 用户可切换的租户 |
| `user_refresh_session` | user_id、token_id、expires_at、revoked_at | 可撤销刷新会话 |
| `external_customer_account` | username、mobile、password_hash、status | 外部买家账号，与后台账号隔离 |
| `auth_audit_outbox` | event_id、tenant_id、action、status、published_at | 认证审计 Outbox |

## 2. 组织库

| 表 | 关键字段 | 说明 |
| --- | --- | --- |
| `tenant` | tenant_code、name、tenant_type、status | 租户；类型包含 `PLATFORM_OVERVIEW/NORMAL` |
| `organization` | tenant_id、organization_id、owner_user_id、parent_id、path、org_type、store_business_type、status、version、deleted_at | 五级组织树；`organization_id` 初始化为自身 ID |
| `organization_user_membership` | tenant_id、organization_id、owner_user_id、user_id、status、deleted_at | 用户组织挂载；唯一键 `(tenant_id,user_id)` |
| `outbox_event` | event_id、aggregate_type/id、event_type、payload_json、status | 组织事件 Outbox |

组织层级：`CLUSTER → REGION → SUBSIDIARY → STORE → GROUP`。`STORE` 使用 `NEW_CAR/PRE_OWNED`。

## 3. 权限库

| 表 | 说明 |
| --- | --- |
| `role` | 平台/租户角色；`scope_level=PLATFORM/TENANT` |
| `permission_action` | 独立动作类型 |
| `permission_resource` | 独立资源类型和 `abac_protected` 开关 |
| `permission_resource_action` | 可配置资源—动作组合 |
| `tenant_role_binding` | 用户—组织—角色绑定 |
| `role_permission` | 租户角色的资源—动作授权 |
| `permission_abac_entity` | 表、主键、租户/组织字段、用户候选字段、行列开放开关 |
| `permission_abac_field` | 实体字段和默认掩码；平台敏感标记已删除 |
| `permission_abac_entity_relation` | 子表通过字段关联继承父表 ABAC；每个 child table 唯一 |
| `permission_abac_capability` | 平台启用的行方向能力和列环境条件 |
| `abac_package` | 租户权限包，绑定结构快照并使用乐观锁 |
| `abac_row_rule` | `parent_mode/self_mode/child_mode/ownership_field` |
| `abac_column_policy` | 按实体保存网络、时间、设备和浏览器条件 |
| `abac_package_binding` | 权限包绑定 `USER/ORGANIZATION` |
| `permission_schema_snapshot` | 已确认结构快照和递增版本 |
| `permission_schema_snapshot_table` | 快照表及行/列规则开放开关 |
| `permission_schema_snapshot_field` | 快照字段和默认敏感级别 |
| `tenant_sensitive_snapshot` | 每租户唯一当前敏感配置 |
| `tenant_sensitive_field` | 租户对字段的掩码策略 |
| `platform_audit_log` | 聚合平台审计 |
| `permission_outbox_event` | 权限审计/目录变更 Outbox |

已删除：`casbin_rule`、`relation_tuple`、旧目录版本表、API/前端映射表和旧 `tenant_abac_policy`。

## 4. 车辆库

| 表 | 关键字段 | 说明 |
| --- | --- | --- |
| `vehicle` | tenant_id、organization_id、brand、series、model、listed_price、status、version | 新车；已移除 owner_user_id |
| `pre_owned_vehicle` | tenant_id、organization_id、VIN、里程、收车成本、inspection_report_json、status、version | 二手车具体车源；已移除 owner_user_id |
| `vehicle_audit_log` | resource_type/id、before_json、after_json | 车辆审计 |
| `vehicle_audit_outbox` | event_id、resource_type/id、status | 车辆审计 Outbox |

检测报告直接覆盖 `inspection_report_json`。没有报告表或分享表。

## 5. 线索库

| 表 | 关键字段 | 说明 |
| --- | --- | --- |
| `sales_lead` | tenant_id、organization_id、vehicle_id、vehicle_type、contact_name、mobile、appointment_at、assignee_user_id、status、version | 线索主表；联系人当前明文保存 |
| `lead_follow_up` | lead_id、actor_user_id、from_status、to_status、content | 跟进记录 |
| `lead_audit_log` | tenant_id、lead_id、action | 线索审计 |
| `lead_audit_outbox` | event_id、lead_id、status | 线索审计 Outbox |

`vehicle_id` 根据 `vehicle_type` 逻辑指向 `vehicle` 或 `pre_owned_vehicle`。

## 6. 拍卖库

| 表 | 关键字段 | 说明 |
| --- | --- | --- |
| `auction` | tenant_id、organization_id、pre_owned_vehicle_id、价格规则、start_at/end_at、current_price/current_bidder_id、status、bid_version、version、created_by | 拍卖主表 |
| `auction_bid` | auction_id、bid_no、user_id、amount、bid_version、idempotency_key | 不可变出价记录 |
| `auction_settlement` | auction_id、winner_user_id、winning_amount、result、confirmed_at | 一场拍卖最多一条结算 |
| `auction_audit_log` | auction_id、before_json、after_json | 拍卖审计 |
| `auction_outbox_event` | event_id、aggregate_id、event_type、payload_json、published_at | 实时事件 Outbox |

`active_vehicle_id` 是生成列，用于限制同一二手车并行活动拍卖。Schema 仍保留 `submitted_by/scheduled_by` 和旧状态兼容，但当前公开 Controller 使用直接发布/下架流程。

## 7. 秒杀库

| 表 | 关键字段 | 说明 |
| --- | --- | --- |
| `flash_sale_campaign` | tenant_id、organization_id、vehicle_id、fixed_price、total_stock、sold_stock、start_at/end_at、status、version、created_by | 新车秒杀活动 |
| `flash_sale_order` | order_no、campaign_id、customer_user_id、amount、status、created_at | 异步落库订单；用户对活动唯一 |

## 8. ABAC 归属约定

- 租户字段、组织字段和用户候选字段由 `permission_abac_entity` 登记，不假设所有表都有同名归属字段。
- `vehicle/pre_owned_vehicle` 没有用户归属字段；需要用户级模式的实体必须实际存在并登记对应字段。
- 子实体可由 `permission_abac_entity_relation` 继承父表的租户/组织范围。
- 所有动态表名和字段名必须来自业务建模器目录，不能来自客户端自由输入。
