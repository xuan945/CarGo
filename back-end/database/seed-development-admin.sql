-- CarGo 开发环境平台超级管理员账号
-- 本脚本可重复执行，不创建租户、组织、成员关系、角色或业务数据

INSERT INTO user_account (
  id, tenant_id, username, password_hash, status, token_version
)
VALUES (
  1,
  1,
  'admin',
  '$2a$12$.YtJ8u9hh0/iE5fiZeJf7eT6VgIX6rm5UKvmoJlM3RrxmJlDcqIee',
  'ACTIVE',
  0
)
ON DUPLICATE KEY UPDATE
  tenant_id = 1,
  password_hash = VALUES(password_hash),
  status = 'ACTIVE',
  token_version = token_version + 1,
  deleted_at = NULL;

DELETE FROM user_refresh_session
WHERE user_id = 1;
