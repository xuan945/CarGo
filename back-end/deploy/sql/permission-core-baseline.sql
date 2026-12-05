-- Additive bootstrap for a fresh CarGo database. This deliberately contains
-- no ALTER, DROP, DELETE, or seed data so it is safe alongside an existing
-- database. Full historical RBAC/ABAC migrations remain a separate operation.

CREATE TABLE IF NOT EXISTS permission_action (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  action_code VARCHAR(32) NOT NULL,
  name VARCHAR(64) NOT NULL,
  description VARCHAR(512) NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  PRIMARY KEY (id),
  UNIQUE KEY uk_permission_action_code (action_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS permission_resource (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  resource_type VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  owner_service VARCHAR(64) NOT NULL,
  description VARCHAR(512) NULL,
  abac_protected TINYINT(1) NOT NULL DEFAULT 1,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  PRIMARY KEY (id),
  UNIQUE KEY uk_permission_resource_type (resource_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS role_permission (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT UNSIGNED NOT NULL,
  role_id BIGINT UNSIGNED NOT NULL,
  resource_type VARCHAR(64) NOT NULL,
  action_code VARCHAR(32) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_role_permission (tenant_id, role_id, resource_type, action_code),
  KEY idx_role_permission_decision (tenant_id, resource_type, action_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS tenant_role_binding (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  organization_id BIGINT UNSIGNED NOT NULL,
  role_id BIGINT UNSIGNED NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_tenant_role_binding (tenant_id, user_id, organization_id, role_id),
  KEY idx_tenant_role_binding_user (tenant_id, user_id, organization_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
