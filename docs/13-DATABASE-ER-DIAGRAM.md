# CarGo 当前数据库 ER 图

> 根据各微服务 `src/main/resources/schema.sql` 及已存在 migration 整理。跨服务数据库没有物理外键，图中的虚线表示通过 ID 建立的业务逻辑关系。

```mermaid
erDiagram
  TENANT ||--o{ ORGANIZATION : contains
  ORGANIZATION ||--o{ ORGANIZATION : parent_of
  ORGANIZATION ||--o| ORGANIZATION_USER_MEMBERSHIP : mounts
  USER_ACCOUNT ||--o| ORGANIZATION_USER_MEMBERSHIP : belongs_to
  USER_ACCOUNT ||--o{ USER_REFRESH_SESSION : owns
  TENANT ||--o{ USER_TENANT_MEMBERSHIP : scopes
  USER_ACCOUNT ||--o{ USER_TENANT_MEMBERSHIP : joins

  TENANT ||--o{ ROLE : owns
  ROLE ||--o{ CASBIN_RULE : grants

  ORGANIZATION ||--o{ VEHICLE : owns
  ORGANIZATION ||--o{ PRE_OWNED_VEHICLE : owns
  ORGANIZATION ||--o{ SALES_LEAD : owns
  USER_ACCOUNT ||--o{ SALES_LEAD : assigned_to
  VEHICLE ||--o{ SALES_LEAD : generates
  PRE_OWNED_VEHICLE ||--o{ AUCTION : auctioned_as
  AUCTION ||--o{ AUCTION_BID : receives
  USER_ACCOUNT ||--o{ AUCTION_BID : bids
  AUCTION ||--o| AUCTION_SETTLEMENT : settles
  SALES_LEAD ||--o{ LEAD_FOLLOW_UP : follows

  AUCTION ||--o{ AUCTION_AUDIT_LOG : audits
  AUCTION ||--o{ AUCTION_OUTBOX_EVENT : emits
  SALES_LEAD ||--o{ LEAD_AUDIT_LOG : audits
  SALES_LEAD ||--o{ LEAD_AUDIT_OUTBOX : emits
  VEHICLE ||--o{ VEHICLE_AUDIT_LOG : audits
  VEHICLE ||--o{ VEHICLE_AUDIT_OUTBOX : emits

  TENANT {
    bigint id PK
    varchar tenant_code UK
    varchar name
    varchar status
  }
  ORGANIZATION {
    bigint id PK
    bigint tenant_id
    bigint parent_id FK
    varchar name
    varchar organization_type
    varchar store_business_type
  }
  USER_ACCOUNT {
    bigint id PK
    varchar username UK
    varchar status
  }
  ORGANIZATION_USER_MEMBERSHIP {
    bigint id PK
    bigint tenant_id
    bigint organization_id FK
    bigint user_id
    varchar status
  }
  ROLE {
    bigint id PK
    bigint tenant_id
    varchar code
    varchar status
  }
  CASBIN_RULE {
    bigint id PK
    varchar ptype
    varchar v0
    varchar v1
    varchar v2
  }
  VEHICLE {
    bigint id PK
    bigint tenant_id
    bigint organization_id
    varchar status
  }
  PRE_OWNED_VEHICLE {
    bigint id PK
    bigint tenant_id
    bigint organization_id
    json inspection_report_json
    varchar status
  }
  SALES_LEAD {
    bigint id PK
    bigint tenant_id
    bigint organization_id
    bigint vehicle_id
    bigint assignee_user_id
    varchar vehicle_type
    varchar status
  }
  AUCTION {
    bigint id PK
    bigint tenant_id
    bigint organization_id
    bigint pre_owned_vehicle_id
    bigint created_by
    bigint current_bidder_id
    varchar status
  }
  AUCTION_BID {
    bigint id PK
    bigint auction_id
    bigint user_id
    decimal bid_amount
  }
  AUCTION_SETTLEMENT {
    bigint id PK
    bigint auction_id UK
    bigint winner_user_id
  }
  LEAD_FOLLOW_UP {
    bigint id PK
    bigint lead_id
    bigint actor_user_id
  }
```

## 关系说明

- `organization.parent_id` 是组织树唯一递归关系；成员通过 `organization_user_membership` 挂载到组织。
- `vehicle` 与 `pre_owned_vehicle` 是分离的车辆主表；二手车检测报告直接存于 `inspection_report_json`，没有独立报告表。
- `auction.active_vehicle_id` 逻辑指向 `pre_owned_vehicle.id`；拍卖出价和结算分别由 `auction_bid`、`auction_settlement` 组成。
- `sales_lead.vehicle_id` 根据 `vehicle_type` 逻辑指向新车或二手车主表；当前 schema 未建立跨服务物理外键。
- `tenant_id`、`organization_id`、`owner_user_id/assignee_user_id` 是 ABAC 行级权限的主要归属字段。
- 审计表和 outbox 表均为各服务本地表，通过业务 ID 关联主表，不参与业务主数据关系。
- `permission_schema_scan`、`permission_resource_action`、`permission_outbox_event` 属于权限服务的配置/事件表；当前权限 schema 未建立资源模型、动作模型的独立物理表，目录数据由迁移版本维护。
