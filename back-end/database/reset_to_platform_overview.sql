-- 保留业务建模器目录/快照、平台角色模板和 ID=1 平台超级管理员
SET FOREIGN_KEY_CHECKS = 0;

DELETE FROM auction_settlement;
DELETE FROM auction_bid;
DELETE FROM auction;
DELETE FROM auction_audit_log;
DELETE FROM auction_outbox_event;
DELETE FROM lead_follow_up;
DELETE FROM sales_lead;
DELETE FROM lead_audit_log;
DELETE FROM lead_audit_outbox;
DELETE FROM pre_owned_vehicle;
DELETE FROM vehicle;
DELETE FROM vehicle_audit_log;
DELETE FROM vehicle_audit_outbox;
DELETE FROM abac_package_binding;
DELETE FROM abac_column_rule;
DELETE FROM abac_row_rule;
DELETE FROM abac_package;
DELETE FROM tenant_role_binding;
DELETE role_permission
FROM role_permission
JOIN role ON role.id = role_permission.role_id
WHERE role.tenant_id IS NOT NULL;
DELETE FROM role WHERE tenant_id IS NOT NULL AND scope_level <> 'PLATFORM';
DELETE FROM organization_user_membership;
DELETE FROM organization;
DELETE FROM tenant;
DELETE FROM user_refresh_session;
DELETE FROM user_tenant_membership;
DELETE FROM user_account WHERE id <> 1;
DELETE FROM auth_audit_outbox;
DELETE FROM outbox_event;
DELETE FROM permission_outbox_event;
DELETE FROM platform_audit_log;

UPDATE user_account
SET tenant_id=1,status='ACTIVE',deleted_at=NULL,token_version=token_version+1
WHERE id=1;

INSERT INTO tenant(id,tenant_code,name,tenant_type,status,created_at,updated_at,deleted_at)
VALUES(1,'platform-overview','平台总览','PLATFORM_OVERVIEW','ACTIVE',CURRENT_TIMESTAMP(3),CURRENT_TIMESTAMP(3),NULL);

INSERT INTO organization(
  id,tenant_id,organization_id,owner_user_id,parent_id,path,org_type,
  store_business_type,name,status,version,created_at,updated_at,deleted_at
) VALUES(
  1,1,1,1,NULL,'/1/','GROUP',NULL,'平台总览','ACTIVE',0,
  CURRENT_TIMESTAMP(3),CURRENT_TIMESTAMP(3),NULL
);

INSERT INTO organization_user_membership(
  id,tenant_id,organization_id,owner_user_id,user_id,status,version,created_at,updated_at,deleted_at
) VALUES(
  1,1,1,1,1,'ACTIVE',0,CURRENT_TIMESTAMP(3),CURRENT_TIMESTAMP(3),NULL
);

INSERT INTO user_tenant_membership(
  id,user_id,tenant_id,status,is_default,created_at,updated_at
) VALUES(1,1,1,'ACTIVE',1,CURRENT_TIMESTAMP(3),CURRENT_TIMESTAMP(3));

-- 保留平台超级管理员的系统角色绑定，使 admin 在重置后仍可管理平台
INSERT INTO tenant_role_binding(tenant_id,user_id,organization_id,role_id,status)
SELECT 1,1,1,id,'ACTIVE'
FROM role
WHERE tenant_id IS NULL
  AND code='PLATFORM_SUPER_ADMIN'
  AND scope_level='PLATFORM'
  AND status='ACTIVE'
  AND deleted_at IS NULL;

SET FOREIGN_KEY_CHECKS = 1;
