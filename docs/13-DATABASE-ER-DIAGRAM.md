# CarGo 当前数据库 ER 图

> 更新时间：2026-08-11。实线为同库物理外键，虚线语义为跨服务逻辑关联。节点仅标记表名，字段写在关系上。

```mermaid
flowchart LR
  tenant[tenant] -->|tenant_id| organization[organization]
  organization -->|parent_id| organization
  organization -->|organization_id| membership[organization_user_membership]
  user[user_account] -->|user_id| membership
  user -->|user_id| userTenant[user_tenant_membership]
  tenant -->|tenant_id| userTenant
  user -->|user_id| refresh[user_refresh_session]

  tenant -.->|tenant_id| role[role]
  role -->|role_id| roleBinding[tenant_role_binding]
  user -.->|user_id| roleBinding
  organization -.->|organization_id| roleBinding
  role -->|role_id| rolePermission[role_permission]
  resource[permission_resource] -->|resource_type| rolePermission
  action[permission_action] -->|action_code| rolePermission
  resource -->|resource_type| resourceAction[permission_resource_action]
  action -->|action_code| resourceAction

  abacEntity[permission_abac_entity] -->|entity_id| abacField[permission_abac_field]
  abacEntity -->|entity_id| rowRule[abac_row_rule]
  abacPackage[abac_package] -->|package_id| rowRule
  abacPackage -->|package_id| columnPolicy[abac_column_policy]
  abacPackage -->|package_id| packageBinding[abac_package_binding]
  snapshot[permission_schema_snapshot] -->|snapshot_id| snapshotTable[permission_schema_snapshot_table]
  snapshotTable -->|snapshot_table_id| snapshotField[permission_schema_snapshot_field]
  tenantSensitive[tenant_sensitive_snapshot] -->|snapshot_id| tenantSensitiveField[tenant_sensitive_field]

  organization -.->|organization_id| vehicle[vehicle]
  organization -.->|organization_id| preowned[pre_owned_vehicle]
  organization -.->|organization_id| lead[sales_lead]
  vehicle -.->|vehicle_id + vehicle_type| lead
  preowned -.->|vehicle_id + vehicle_type| lead
  lead -->|lead_id| follow[lead_follow_up]

  preowned -.->|pre_owned_vehicle_id| auction[auction]
  auction -->|auction_id| bid[auction_bid]
  auction -->|auction_id| settlement[auction_settlement]
  user -.->|user_id| bid

  vehicle -.->|vehicle_id| campaign[flash_sale_campaign]
  campaign -->|campaign_id| flashOrder[flash_sale_order]
  customer[external_customer_account] -.->|customer_user_id| flashOrder
```

## 说明

- 权限服务不使用 `casbin_rule`；Casbin 策略由角色绑定和角色权限加载。
- `permission_abac_entity_relation` 通过 `parent_table/field → child_table/field` 保存可配置的父子实体关系，因此不画成固定业务外键。
- 车辆、线索、拍卖和秒杀之间是跨服务逻辑关联，没有数据库物理外键。
- 审计与 Outbox 表通过资源 ID 关联主表，为避免影响主业务关系可读性未全部绘制。
