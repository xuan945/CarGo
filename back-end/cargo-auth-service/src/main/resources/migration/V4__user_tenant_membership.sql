-- 账号是平台级身份；租户归属改由成员关系维护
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

-- 为既有账号保留原租户归属，迁移后新关联统一写入关系表
INSERT IGNORE INTO user_tenant_membership(user_id, tenant_id, status, is_default)
SELECT id, tenant_id, 'ACTIVE', 1 FROM user_account;
