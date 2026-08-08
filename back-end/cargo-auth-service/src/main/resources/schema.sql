-- 认证服务最小账号表：组织、角色等数据由后续独立服务维护。
CREATE TABLE IF NOT EXISTS user_account (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT UNSIGNED NOT NULL,
  username VARCHAR(64) NOT NULL,
  full_name VARCHAR(64) NULL,
  password_hash VARCHAR(100) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  token_version BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  deleted_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS user_tenant_membership (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  tenant_id BIGINT UNSIGNED NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  is_default TINYINT(1) NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_tenant_membership (user_id, tenant_id),
  KEY idx_user_tenant_active (user_id, status, is_default),
  CONSTRAINT fk_user_tenant_membership_user FOREIGN KEY (user_id) REFERENCES user_account(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 仅保存 refresh JWT 的 jti，不保存令牌明文，泄露数据库时无法直接伪造令牌。
CREATE TABLE IF NOT EXISTS user_refresh_session (
  id CHAR(36) NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  token_id CHAR(36) NOT NULL,
  expires_at DATETIME(3) NOT NULL,
  revoked_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_token_id (token_id),
  KEY idx_user_active (user_id, revoked_at, expires_at),
  CONSTRAINT fk_refresh_session_user FOREIGN KEY (user_id) REFERENCES user_account(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS auth_audit_outbox (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT, event_id VARCHAR(64) NOT NULL,
  tenant_id BIGINT UNSIGNED NOT NULL, actor_user_id BIGINT UNSIGNED NULL,
  action VARCHAR(64) NOT NULL, resource_type VARCHAR(32) NOT NULL, resource_id VARCHAR(128) NULL,
  request_id VARCHAR(64) NULL, outcome VARCHAR(20) NOT NULL DEFAULT 'SUCCESS',
  status VARCHAR(20) NOT NULL DEFAULT 'NEW', created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  published_at DATETIME(3) NULL, PRIMARY KEY(id), UNIQUE KEY uk_auth_audit_outbox_event(event_id),
  KEY idx_auth_audit_outbox(status,created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 公开交易端账号与后台 user_account 完全隔离
CREATE TABLE IF NOT EXISTS external_customer_account (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  username VARCHAR(64) NOT NULL,
  mobile VARCHAR(32) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  token_version BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_external_customer_username (username),
  UNIQUE KEY uk_external_customer_mobile (mobile)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
