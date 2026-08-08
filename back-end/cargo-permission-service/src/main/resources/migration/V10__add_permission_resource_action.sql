CREATE TABLE IF NOT EXISTS permission_resource_action (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  resource_type VARCHAR(64) NOT NULL,
  action_code VARCHAR(32) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_permission_resource_action (resource_type, action_code),
  KEY idx_permission_resource_action_code (action_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
