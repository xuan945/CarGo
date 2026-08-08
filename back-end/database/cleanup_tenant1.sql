-- 精确清理租户编码 tenant1 的租户范围数据；平台用户账号保留为可重新分配状态。
SET @target_tenant_id = (
  SELECT id FROM tenant WHERE tenant_code = 'tenant1' LIMIT 1
);

SET FOREIGN_KEY_CHECKS = 0;

DELETE settlement FROM auction_settlement settlement
JOIN auction ON auction.id = settlement.auction_id
WHERE auction.tenant_id = @target_tenant_id;
DELETE bid FROM auction_bid bid
JOIN auction ON auction.id = bid.auction_id
WHERE auction.tenant_id = @target_tenant_id;
DELETE outbox_record FROM auction_outbox_event outbox_record
JOIN auction ON auction.id = outbox_record.aggregate_id
WHERE auction.tenant_id = @target_tenant_id;
DELETE FROM auction WHERE tenant_id = @target_tenant_id;
DELETE FROM auction_audit_log WHERE tenant_id = @target_tenant_id;

DELETE follow_up FROM lead_follow_up follow_up
JOIN sales_lead lead_record ON lead_record.id = follow_up.lead_id
WHERE lead_record.tenant_id = @target_tenant_id;
DELETE FROM sales_lead WHERE tenant_id = @target_tenant_id;
DELETE FROM lead_audit_log WHERE tenant_id = @target_tenant_id;
DELETE FROM lead_audit_outbox WHERE tenant_id = @target_tenant_id;

DELETE FROM pre_owned_vehicle WHERE tenant_id = @target_tenant_id;
DELETE FROM vehicle WHERE tenant_id = @target_tenant_id;
DELETE FROM vehicle_audit_log WHERE tenant_id = @target_tenant_id;
DELETE FROM vehicle_audit_outbox WHERE tenant_id = @target_tenant_id;

DELETE FROM abac_package_binding WHERE tenant_id = @target_tenant_id;
DELETE FROM abac_column_rule WHERE tenant_id = @target_tenant_id;
DELETE FROM abac_row_rule WHERE tenant_id = @target_tenant_id;
DELETE FROM abac_package WHERE tenant_id = @target_tenant_id;
DELETE FROM tenant_role_binding WHERE tenant_id = @target_tenant_id;
DELETE FROM role_permission WHERE tenant_id = @target_tenant_id;
DELETE FROM role WHERE tenant_id = @target_tenant_id;

DELETE FROM user_refresh_session
WHERE user_id IN (
  SELECT user_id FROM user_tenant_membership WHERE tenant_id = @target_tenant_id
);
UPDATE user_account account
SET account.tenant_id = COALESCE((
  SELECT MIN(membership.tenant_id)
  FROM user_tenant_membership membership
  WHERE membership.user_id = account.id
    AND membership.tenant_id <> @target_tenant_id
    AND membership.status = 'ACTIVE'
), 1),
account.token_version = account.token_version + 1
WHERE account.tenant_id = @target_tenant_id;
DELETE FROM user_tenant_membership WHERE tenant_id = @target_tenant_id;

DELETE FROM organization_user_membership WHERE tenant_id = @target_tenant_id;
DELETE FROM organization WHERE tenant_id = @target_tenant_id;
DELETE FROM auth_audit_outbox WHERE tenant_id = @target_tenant_id;
DELETE FROM outbox_event WHERE tenant_id = @target_tenant_id;
DELETE FROM permission_outbox_event WHERE tenant_id = @target_tenant_id;
DELETE FROM platform_audit_log WHERE tenant_id = @target_tenant_id;
DELETE FROM tenant WHERE id = @target_tenant_id;

SET FOREIGN_KEY_CHECKS = 1;
