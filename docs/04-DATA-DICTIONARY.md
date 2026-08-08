# CarGo 数据字典与核心表结构

> 【2026-08 权限重构】权限服务数据模型、组织角色绑定和 ABAC 配置表将按 [重构计划](11-PERMISSION-REFACTOR-PLAN.md) 替换；当前表结构为重构前基线。

## 1. 约定

- 数据库：MySQL 8；主键为 `BIGINT UNSIGNED`（雪花 ID）；金额为 `DECIMAL(18,2)`；时间为 `DATETIME(3)` UTC。
- 业务表通用字段：`id`、`created_at`、`created_by`、`updated_at`、`updated_by`、`version`、`deleted_at`（逻辑删除）。
- `auction`、`sales_lead`、`organization`、`vehicle`、`pre_owned_vehicle` 五类主表均保留 `tenant_id`、`organization_id`、`owner_user_id` 三类归属字段，作为 ABAC 行级判定的固定输入；服务端从令牌和资源归属校验，禁止信任客户端传入的租户 ID。

## 2. 组织与身份

### `tenant`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | bigint | 租户 ID |
| `tenant_code` | varchar(64) | 唯一编码 |
| `name` | varchar(128) | 集团/企业名称 |
| `status` | varchar(20) | `PENDING/ACTIVE/SUSPENDED` |

### `organization`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `tenant_id` | bigint | 所属租户，索引 |
| `organization_id` | bigint | 当前组织自身 ID；创建后与 `id` 一致，供组织资源的 ABAC 组织范围判定 |
| `owner_user_id` | bigint | 创建/责任人；供 `SELF` 数据范围判定 |
| `parent_id` | bigint | 父组织，根节点为空 |
| `path` | varchar(1024) | 物化路径，仅用于快速树查询；授权以关系校验为准 |
| `org_type` | varchar(20) | `GROUP/REGION/SUBSIDIARY/STORE` |
| `store_business_type` | varchar(20) | 仅 `STORE` 使用：`NEW_CAR/PRE_OWNED`；其他组织为空 |

组织类型层级固定为 `GROUP → REGION → SUBSIDIARY → STORE`：`GROUP` 只能作为根节点，非根组织必须是父组织的下一层级。
| `name` | varchar(128) | 名称 |
| `status` | varchar(20) | `ACTIVE/DISABLED` |

`organization` 仅逻辑删除。删除前必须是叶子节点且不存在有效成员、未完结拍卖和待处理车辆/线索；组织移动和类型/状态修改使用通用 `version` 做乐观锁。

索引：`uk_tenant_parent_name(tenant_id,parent_id,name)`（仅未删除记录），`idx_tenant_path(tenant_id,path)`，`idx_tenant_parent_status(tenant_id,parent_id,status)`。

### `user_account` 与 `organization_user_membership`

| 表/字段 | 类型 | 说明 |
| --- | --- | --- |
| `user_account.id` | bigint | 用户 ID |
| `user_account.mobile` | varchar(32) | 加密存储，检索使用哈希列 |
| `user_account.status` | varchar(20) | `ACTIVE/DISABLED/LOCKED` |
| `organization_user_membership.user_id` | bigint | 用户 |
| `organization_user_membership.tenant_id,organization_id,owner_user_id` | bigint | 成员关系的租户、组织及创建责任归属；用于 ABAC 判定 |
| `organization_user_membership.organization_id` | bigint | 组织 |
| `organization_user_membership.status` | varchar(20) | `ACTIVE/INACTIVE` |
| `organization_user_membership.joined_at` | datetime(3) | 加入组织时间 |
| `organization_user_membership.inactivated_at` | datetime(3) | 最近停用时间；移除成员关系时保留在逻辑删除记录中 |

唯一索引：`uk_org_user(organization_id,user_id)`（仅未删除记录）。成员关系移除使用逻辑删除，并同步删除其有效 `organization_membership_role` 和 `relation_tuple`；成员关系停用不删除记录。

### `role`、`organization_membership_role`、`casbin_rule` 与 `relation_tuple`

| 表 | 关键字段 | 说明 |
| --- | --- | --- |
| `role` | `tenant_id,code,name,description,scope_type,is_builtin,status` | 内置或租户自定义角色；`is_builtin=1` 的角色不可修改代码或删除 |
| `organization_membership_role` | `organization_membership_id,role_id,organization_id` | 用户成员关系的域内角色；成员关系移除或角色删除前必须解除绑定 |
| `casbin_rule` | `ptype,v0,v1,v2,v3,v4,v5` | Casbin 持久化策略表；仅权限中心写入 |
| `relation_tuple` | `subject_type,subject_id,relation,object_type,object_id,expires_at` | ReBAC 关系：成员、管理、归属、二手车报告共享、拍卖卖方归属 |

`permission_change_log`：记录可视化权限配置的变更单，字段包括 `change_no`、`operator_user_id`、`scope_type/id`、`before_json`、`after_json`、`affected_subject_count`、`status` 和 `applied_at`。策略实际生效后关联对应审计日志和策略版本。

`role` 约束：`code` 在租户范围唯一且创建后不可变，`status` 为 `ACTIVE/DISABLED`；删除仅允许 `is_builtin=0`、无有效 `organization_membership_role` 绑定的角色。角色实体变化和角色权限配置变化均写入 `permission_change_log`，并发布 `policy.changed`。

`relation_tuple` 索引：`idx_subject(subject_type,subject_id,relation,expires_at)`、`idx_object(object_type,object_id,relation,expires_at)`；唯一键含主体、关系、客体与条件。

`platform_audit_log` 是统一审计检索表，`event_id` 全局唯一用于 RabbitMQ 至少一次投递下的消费幂等。Auth、Organization、Vehicle、Lead 和 Auction 在业务审计事务内写各自 Outbox，提交后统一发布 `audit.created`；事件只携带租户、操作者、服务、动作、资源、requestId 和结果，不传输密码、令牌、联系方式或业务前后快照。

### 业务建模器资源目录

业务建模器表属于 `cargo-permission-service`，为平台级配置，所有记录 `tenant_id` 为 `NULL`；只有平台超级管理员可写。它们不替代业务表，也不保存具体业务数据。

| 表 | 关键字段 | 说明 |
| --- | --- | --- |
| `permission_catalog_release` | `catalog_version,status,snapshot_json,validated_at,published_at` | 目录版本与全量发布快照；状态为 `DRAFT/VALIDATED/PUBLISHED/DISCARDED`，任一时刻只有一个 `PUBLISHED` 版本；历史发布版本只读保留，不提供回滚发布 |
| `permission_resource_model` | `catalog_version,resource_type,display_name,owner_service,tenant_field,organization_field,primary_key_field,status` | 可授权资源实体；`resource_type` 在全局唯一，受数据范围控制的资源三项归属字段必填 |
| `permission_action_model` | `catalog_version,permission_code,resource_type,action,display_name,scope_modes,supports_abac,status` | 稳定权限点；`permission_code` 全局唯一，不以 URL 作为标识 |
| `permission_field_model` | `catalog_version,field_code,resource_type,source_field,data_type,sensitivity_level,supports_masking,mask_strategies,supports_condition,status` | 可展示字段、敏感分级与可作为 ABAC 条件的字段 |
| `permission_attribute_model` | `catalog_version,attribute_key,display_name,source_type,data_type,allowed_operators,allowed_values,status` | 预定义 ABAC 属性；不保存脚本或任意表达式 |
| `permission_relation_model` | `catalog_version,relation_code,subject_type,object_type,owner_service,context_type,supports_expiry,revocation_mode,projection_mode,status` | 可用于 ReBAC 的关系定义；业务服务维护关系事实 |
| `permission_api_mapping` | `catalog_version,permission_code,owner_service,http_method,path_template,resource_id_source,status` | 权限点到后端最终授权 API 的映射；同一方法和路径模板唯一 |
| `permission_frontend_mapping` | `catalog_version,permission_code,app_domain,route_path,component_key,element_key,status` | 权限点到前端路由、菜单或按钮的展示映射；不替代后端鉴权 |
| `permission_schema_scan` | `snapshot_id,table_name,field_name,sensitivity_level` | 已确认的数据库字段快照；每行一个字段，扫描源与未确认结果不落库 |
| `permission_resource_action` | `resource_type,action_code` | 资源可配置动作关联；动作必须来自平台动作类型配置，RBAC 角色权限和 Casbin 策略仅接受已关联组合 |

公共字段包含 `id`、`created_at/by`、`updated_at/by`、`version` 和 `deleted_at`。目录对象不得跨版本引用；策略、映射和目录对象均通过 `catalog_version` 可追溯。发布记录必须保留 `snapshot_json`，用于权限预览、审计和失败回滚。

Neo4j 不增加业务主表：其节点和边由 `organization`、`organization_user_membership`、`organization_membership_role`、`relation_tuple`、`vehicle`、`pre_owned_vehicle` 与 `auction` 的 Outbox 事件投影生成。图谱只存 `external_id`、`tenant_id`、类型、状态和关系有效期；禁止复制个人联系方式、VIN、成本、检测明细、出价金额或完整审计内容。

## 3. 车辆、报告与线索

### `vehicle`（新车）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `tenant_id,organization_id,owner_user_id` | bigint | 租户、门店与责任人归属；ABAC 行级判定字段 |
| `brand,series,model` | varchar | 品牌、车系、车型 |
| `listed_price` | decimal(18,2) | 对外展销价 |
| `status` | varchar(20) | `DRAFT/PUBLISHED/OFF_SHELF/SOLD` |

约束：`organization_id` 必须属于 `store_business_type=NEW_CAR` 的门店。索引：`idx_public_search(status,brand,listed_price)`，`idx_org_status(tenant_id,organization_id,status)`。

### `pre_owned_vehicle`（二手车具体车源）

| 表/字段 | 类型 | 说明 |
| --- | --- | --- |
| `pre_owned_vehicle.tenant_id,organization_id,owner_user_id` | bigint | 租户、二手车门店与责任人归属；组织必须为 `PRE_OWNED` 门店，且为 ABAC 行级判定字段 |
| `pre_owned_vehicle.brand,series,model` | varchar | 品牌、车系、车型 |
| `pre_owned_vehicle.vin,vin_hash` | varchar | VIN 加密存储及唯一检索哈希 |
| `pre_owned_vehicle.first_registration_date,mileage_km,transfer_count` | date/int/int | 上牌时间、里程、过户次数 |
| `pre_owned_vehicle.condition_summary` | varchar(1024) | 车况摘要 |
| `pre_owned_vehicle.listed_price,acquisition_cost` | decimal(18,2) | 对外展销价与敏感收车成本 |
| `pre_owned_vehicle.inspection_report_json` | json | 当前检测报告内容，直接覆盖且无业务版本 |
| `pre_owned_vehicle.status` | varchar(20) | `DRAFT/PUBLISHED/OFF_SHELF/SOLD` |

索引：`uk_pre_owned_vin(vin_hash)`，`idx_pre_owned_public_search(status,brand,listed_price)`，`idx_pre_owned_org_status(tenant_id,organization_id,status)`。报告更新使用 `PUT` 直接覆盖 `inspection_report_json` 和通用更新时间；不建立独立检测报告表。覆盖前后的 JSON 写入 `audit_log.before_json/after_json`。

### `sales_lead` 与 `lead_follow_up`

| 表/字段 | 类型 | 说明 |
| --- | --- | --- |
| `sales_lead.vehicle_id` | bigint | 意向车辆 |
| `sales_lead.tenant_id,organization_id,owner_user_id` | bigint | 租户、归属门店和责任人字段；归属字段用于 ABAC 基础隔离，实际访问再由 Lead ReBAC 判断 |
| `sales_lead.contact_name/mobile` | varchar | 加密存储，手机另有哈希 |
| `sales_lead.assignee_user_id` | bigint | 分配销售 |
| `sales_lead.status` | varchar(20) | `NEW/CONTACTED/APPOINTED/VISITED/WON/LOST` |
| `lead_follow_up.lead_id` | bigint | 线索 |
| `lead_follow_up.content` | text | 跟进记录 |

## 4. 拍卖与竞价

### `auction`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `tenant_id,organization_id,owner_user_id,pre_owned_vehicle_id` | bigint | 租户、二手车门店、责任人归属和唯一拍卖车源；前三项用于 ABAC 行级判定 |
| `auction_no` | varchar(64) | 唯一业务编号 |
| `auction_type` | varchar(20) | 一期固定 `ENGLISH` |
| `starting_price,reserve_price,min_increment` | decimal(18,2) | 竞价规则 |
| `start_at,end_at` | datetime(3) | 当前有效时间窗 |
| `extension_threshold_sec,extension_sec` | int | 自动延时规则 |
| `current_price` | decimal(18,2) | 异步落库快照，非竞价判定源 |
| `current_bidder_id` | bigint | 当前领先人，受控读取 |
| `status` | varchar(20) | `DRAFT/PENDING_REVIEW/RUNNING/SETTLING/SUCCESS/FAILED/CANCELLED` |
| `bid_version` | bigint | 最后成功出价版本 |

| `winner_user_id,winning_amount,result,settled_at,confirmed_at` | bigint/decimal/varchar/datetime | 结拍与确认结果直接保存在拍卖聚合，避免单独结果表 |

索引：`uk_auction_no(auction_no)`，`uk_active_pre_owned_vehicle(pre_owned_vehicle_id,status)`（仅草稿、待审核或运行状态），`idx_status_end(status,end_at)`。Demo 不建立 `auction_qualification`、保证金、买方企业资格或 `auction_settlement` 表；竞拍资格仅由启用账号、卖方回避关系和拍卖状态在 Redis Lua 中判断。

### `auction_bid`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `auction_id` | bigint | 拍卖，分区/分片键候选 |
| `bid_no` | varchar(64) | 全局唯一出价号 |
| `user_id` | bigint | 出价注册用户；不要求买方租户或企业主体 |
| `amount` | decimal(18,2) | 成功报价 |
| `bid_version` | bigint | 单拍卖单调递增版本 |
| `idempotency_key` | varchar(128) | 请求幂等键 |
| `accepted_at` | datetime(3) | Redis 接受时间 |

唯一键：`uk_bid_no(bid_no)`、`uk_bid_idempotency(auction_id,user_id,idempotency_key)`、`uk_bid_version(auction_id,bid_version)`；索引：`idx_auction_time(auction_id,accepted_at desc)`。

## 5. 可靠事件与审计

### `outbox_event`

字段：`event_id`、`aggregate_type`、`aggregate_id`、`event_type`、`payload_json`、`status`（`NEW/PUBLISHED/FAILED`）、`retry_count`、`occurred_at`。唯一键 `event_id`，索引 `idx_status_time(status,occurred_at)`。事务写库后由投递器通过 RabbitMQ publisher confirm 投递至持久化 `cargo.events` exchange，防止业务成功但消息丢失。

### `audit_log`

字段：`tenant_id`、`organization_id`、`actor_user_id`、`action`、`resource_type`、`resource_id`、`decision`、`policy_version`、`request_id`、`ip_hash`、`before_json`、`after_json`、`occurred_at`。按月分区，最少保留期限由合规要求确定；应用账号只允许追加，不允许更新或删除。
