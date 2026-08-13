-- 账号与租户是多对多关系，租户归属只保存在 user_tenant_membership。
-- 移除历史遗留的单一默认租户列，允许账号在创建时暂不分配租户。
ALTER TABLE user_account
  DROP COLUMN tenant_id;
