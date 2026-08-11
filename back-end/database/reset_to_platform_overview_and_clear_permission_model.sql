-- 此脚本按用户授权执行破坏性重置：只保留平台总览租户（ID=1）和平台管理员（ID=1）。
SET FOREIGN_KEY_CHECKS = 0;

DELETE FROM auction_settlement;
DELETE FROM auction_bid;
DELETE FROM auction_outbox_event;
DELETE FROM auction_audit_log;
DELETE FROM auction;
DELETE FROM flash_sale_order;
DELETE FROM flash_sale_campaign;
DELETE FROM lead_follow_up;
DELETE FROM lead_audit_log;
DELETE FROM lead_audit_outbox;
DELETE FROM sales_lead;
DELETE FROM vehicle_audit_log;
DELETE FROM vehicle_audit_outbox;
DELETE FROM pre_owned_vehicle;
DELETE FROM vehicle;

DELETE FROM tenant_sensitive_field;
DELETE FROM tenant_sensitive_snapshot;
DELETE FROM abac_column_policy;
DELETE FROM abac_column_rule;
DELETE FROM abac_row_rule;
DELETE FROM abac_package_binding;
DELETE FROM abac_package;

DELETE FROM tenant_role_binding;
DELETE FROM role_permission;
DELETE FROM role WHERE tenant_id IS NOT NULL;

DELETE FROM user_refresh_session;
DELETE FROM user_tenant_membership;
DELETE FROM organization_user_membership;
DELETE FROM organization;
DELETE FROM external_customer_account;
DELETE FROM user_account WHERE id <> 1;

DELETE FROM auth_audit_outbox;
DELETE FROM outbox_event;
DELETE FROM permission_outbox_event;
DELETE FROM platform_audit_log;

-- 清空业务建模器和 ABAC 实体字段目录及扫描快照。
DELETE FROM permission_abac_field;
DELETE FROM permission_abac_entity;
DELETE FROM permission_resource_action;
DELETE FROM permission_resource;
DELETE FROM permission_action;
DELETE FROM permission_schema_snapshot_field;
DELETE FROM permission_schema_snapshot_table;
DELETE FROM permission_schema_snapshot;

DELETE FROM tenant WHERE id <> 1;

UPDATE user_account
SET tenant_id = 1,
    status = 'ACTIVE',
    deleted_at = NULL,
    token_version = token_version + 1
WHERE id = 1;

UPDATE tenant
SET tenant_code = 'platform-overview',
    name = '平台总览',
    tenant_type = 'PLATFORM_OVERVIEW',
    status = 'ACTIVE',
    deleted_at = NULL
WHERE id = 1;

INSERT INTO organization(
  id, tenant_id, organization_id, owner_user_id, parent_id, path, org_type,
  store_business_type, name, status, version, created_at, updated_at, deleted_at
) VALUES (
  1, 1, 1, 1, NULL, '/1/', 'GROUP',
  NULL, '平台总览', 'ACTIVE', 0, CURRENT_TIMESTAMP(3), CURRENT_TIMESTAMP(3), NULL
);

INSERT INTO organization_user_membership(
  id, tenant_id, organization_id, owner_user_id, user_id, status, version, created_at, updated_at, deleted_at
) VALUES (
  1, 1, 1, 1, 1, 'ACTIVE', 0, CURRENT_TIMESTAMP(3), CURRENT_TIMESTAMP(3), NULL
);

INSERT INTO user_tenant_membership(
  id, user_id, tenant_id, status, is_default, created_at, updated_at
) VALUES (
  1, 1, 1, 'ACTIVE', 1, CURRENT_TIMESTAMP(3), CURRENT_TIMESTAMP(3)
);

INSERT INTO tenant_role_binding(tenant_id, user_id, organization_id, role_id, status)
SELECT 1, 1, 1, id, 'ACTIVE'
FROM role
WHERE tenant_id IS NULL
  AND code = 'PLATFORM_SUPER_ADMIN'
  AND scope_level = 'PLATFORM'
  AND status = 'ACTIVE'
  AND deleted_at IS NULL;

SET FOREIGN_KEY_CHECKS = 1;
