-- CarGo 开发环境平台超级管理员账号
-- 调用前在同一 SQL 会话设置 @cargo_bootstrap_password_hash 为本机生成的 BCrypt 哈希
-- 已有账号的密码不会被此初始化脚本覆盖

INSERT INTO user_account (
  id, username, password_hash, status, token_version
)
SELECT
  1,
  'admin',
  @cargo_bootstrap_password_hash,
  'ACTIVE',
  0
WHERE CHAR_LENGTH(@cargo_bootstrap_password_hash) = 60
  AND LEFT(@cargo_bootstrap_password_hash, 4) IN ('$2a$', '$2b$', '$2y$')
  AND NOT EXISTS (SELECT 1 FROM user_account WHERE id = 1 OR username = 'admin');
