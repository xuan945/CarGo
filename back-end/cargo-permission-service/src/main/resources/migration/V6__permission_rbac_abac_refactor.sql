ALTER TABLE role ADD COLUMN scope_level VARCHAR(20) NOT NULL DEFAULT 'TENANT' AFTER description;
UPDATE role SET scope_level='PLATFORM' WHERE tenant_id IS NULL;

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

CREATE TABLE IF NOT EXISTS permission_abac_entity (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  resource_type VARCHAR(64) NOT NULL,
  owner_service VARCHAR(64) NOT NULL,
  schema_name VARCHAR(128) NOT NULL,
  table_name VARCHAR(128) NOT NULL,
  primary_key_field VARCHAR(64) NOT NULL,
  tenant_field VARCHAR(64) NOT NULL,
  organization_field VARCHAR(64) NULL,
  user_fields_json JSON NOT NULL,
  tenant_visible TINYINT(1) NOT NULL DEFAULT 1,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  PRIMARY KEY (id),
  UNIQUE KEY uk_permission_abac_table (owner_service, schema_name, table_name),
  UNIQUE KEY uk_permission_abac_resource (resource_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS permission_abac_field (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  entity_id BIGINT UNSIGNED NOT NULL,
  field_name VARCHAR(64) NOT NULL,
  data_type VARCHAR(64) NOT NULL,
  column_comment VARCHAR(512) NULL,
  primary_key_flag TINYINT(1) NOT NULL DEFAULT 0,
  indexed_flag TINYINT(1) NOT NULL DEFAULT 0,
  sensitive_flag TINYINT(1) NOT NULL DEFAULT 0,
  default_mask_strategy VARCHAR(20) NOT NULL DEFAULT 'NONE',
  tenant_visible TINYINT(1) NOT NULL DEFAULT 1,
  PRIMARY KEY (id),
  UNIQUE KEY uk_permission_abac_field (entity_id, field_name),
  CONSTRAINT fk_permission_abac_field_entity FOREIGN KEY (entity_id) REFERENCES permission_abac_entity(id) ON DELETE CASCADE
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

CREATE TABLE IF NOT EXISTS abac_package (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT UNSIGNED NOT NULL,
  code VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  description VARCHAR(512) NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  version BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  deleted_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_abac_package_code (tenant_id, code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS abac_row_rule (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT UNSIGNED NOT NULL,
  package_id BIGINT UNSIGNED NOT NULL,
  entity_id BIGINT UNSIGNED NOT NULL,
  scope_type VARCHAR(40) NOT NULL,
  user_field VARCHAR(64) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_abac_row_rule (tenant_id, package_id, entity_id),
  CONSTRAINT fk_abac_row_rule_package FOREIGN KEY (package_id) REFERENCES abac_package(id) ON DELETE CASCADE,
  CONSTRAINT fk_abac_row_rule_entity FOREIGN KEY (entity_id) REFERENCES permission_abac_entity(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS abac_column_rule (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT UNSIGNED NOT NULL,
  package_id BIGINT UNSIGNED NOT NULL,
  field_id BIGINT UNSIGNED NOT NULL,
  mask_strategy VARCHAR(20) NOT NULL,
  trusted_network_only TINYINT(1) NOT NULL DEFAULT 0,
  time_start TIME NULL,
  time_end TIME NULL,
  device_types_json JSON NULL,
  browsers_json JSON NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_abac_column_rule (tenant_id, package_id, field_id),
  CONSTRAINT fk_abac_column_rule_package FOREIGN KEY (package_id) REFERENCES abac_package(id) ON DELETE CASCADE,
  CONSTRAINT fk_abac_column_rule_field FOREIGN KEY (field_id) REFERENCES permission_abac_field(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS abac_package_binding (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT UNSIGNED NOT NULL,
  package_id BIGINT UNSIGNED NOT NULL,
  subject_type VARCHAR(20) NOT NULL,
  subject_id BIGINT UNSIGNED NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  PRIMARY KEY (id),
  UNIQUE KEY uk_abac_package_binding (tenant_id, subject_type, subject_id),
  CONSTRAINT fk_abac_package_binding_package FOREIGN KEY (package_id) REFERENCES abac_package(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
