-- 共享 MySQL 5.7 的增量修复：保留现有数据，不运行历史 DROP/DELETE 迁移。
-- 新建缺失表的定义来自 V6/V12/V15/V20/V27，直接采用当前最终结构。
-- 仅适用于本次确认的最小基线；已有旧版 ABAC 表必须另行审查迁移，不能靠本文件升级。
SET NAMES utf8mb4;

-- MySQL 5.7 没有 ADD COLUMN IF NOT EXISTS，先查询元数据，支持重复执行。
SET @ddl = IF(
  EXISTS(SELECT 1 FROM information_schema.columns
         WHERE table_schema=DATABASE() AND table_name='role' AND column_name='scope_level'),
  'SELECT 1',
  'ALTER TABLE role ADD COLUMN scope_level VARCHAR(20) NOT NULL DEFAULT ''TENANT'' AFTER description'
);
PREPARE bootstrap_ddl FROM @ddl;
EXECUTE bootstrap_ddl;
DEALLOCATE PREPARE bootstrap_ddl;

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
  row_rule_visible TINYINT(1) NOT NULL DEFAULT 0,
  column_rule_visible TINYINT(1) NOT NULL DEFAULT 0,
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
  schema_snapshot_id VARCHAR(64) NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  version BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  deleted_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_abac_package_code (tenant_id, code)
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

CREATE TABLE IF NOT EXISTS permission_schema_snapshot (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  snapshot_id VARCHAR(64) NOT NULL,
  snapshot_version INT UNSIGNED NOT NULL,
  default_sensitivity_level VARCHAR(32) NOT NULL DEFAULT 'NO_MASKING',
  table_count INT UNSIGNED NOT NULL DEFAULT 0,
  field_count INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_schema_snapshot_id (snapshot_id),
  UNIQUE KEY uk_schema_snapshot_version (snapshot_version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS permission_schema_snapshot_table (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  snapshot_id VARCHAR(64) NOT NULL,
  table_name VARCHAR(128) NOT NULL,
  tenant_visible TINYINT(1) NOT NULL DEFAULT 1,
  row_rule_visible TINYINT(1) NOT NULL DEFAULT 0,
  column_rule_visible TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_schema_snapshot_table (snapshot_id, table_name),
  CONSTRAINT fk_schema_snapshot_table_snapshot FOREIGN KEY (snapshot_id)
    REFERENCES permission_schema_snapshot(snapshot_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS permission_schema_snapshot_field (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  snapshot_table_id BIGINT UNSIGNED NOT NULL,
  field_name VARCHAR(128) NOT NULL,
  sensitivity_level VARCHAR(32) NOT NULL DEFAULT 'NO_MASKING',
  PRIMARY KEY (id),
  UNIQUE KEY uk_schema_snapshot_field (snapshot_table_id, field_name),
  CONSTRAINT fk_schema_snapshot_field_table FOREIGN KEY (snapshot_table_id)
    REFERENCES permission_schema_snapshot_table(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS tenant_sensitive_snapshot (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT UNSIGNED NOT NULL,
  snapshot_version INT UNSIGNED NOT NULL,
  source_snapshot_id VARCHAR(64) NOT NULL,
  created_by BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_tenant_sensitive_current (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS tenant_sensitive_field (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  snapshot_id BIGINT UNSIGNED NOT NULL,
  entity_id BIGINT UNSIGNED NOT NULL,
  field_id BIGINT UNSIGNED NOT NULL,
  mask_strategy VARCHAR(20) NOT NULL DEFAULT 'NONE',
  PRIMARY KEY (id),
  UNIQUE KEY uk_tenant_sensitive_field (snapshot_id, field_id),
  KEY idx_tenant_sensitive_entity (snapshot_id, entity_id),
  CONSTRAINT fk_tenant_sensitive_snapshot FOREIGN KEY (snapshot_id)
    REFERENCES tenant_sensitive_snapshot(id) ON DELETE CASCADE,
  CONSTRAINT fk_tenant_sensitive_entity FOREIGN KEY (entity_id)
    REFERENCES permission_abac_entity(id),
  CONSTRAINT fk_tenant_sensitive_field FOREIGN KEY (field_id)
    REFERENCES permission_abac_field(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS abac_column_policy (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT UNSIGNED NOT NULL,
  package_id BIGINT UNSIGNED NOT NULL,
  entity_id BIGINT UNSIGNED NOT NULL,
  trusted_network_only TINYINT(1) NOT NULL DEFAULT 0,
  time_ranges_json JSON NULL,
  pc_only TINYINT(1) NOT NULL DEFAULT 0,
  chromium_browser_only TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_abac_column_policy (tenant_id, package_id, entity_id),
  KEY idx_abac_column_policy_resolve (tenant_id, package_id),
  CONSTRAINT fk_abac_column_policy_package FOREIGN KEY (package_id)
    REFERENCES abac_package(id) ON DELETE CASCADE,
  CONSTRAINT fk_abac_column_policy_entity FOREIGN KEY (entity_id)
    REFERENCES permission_abac_entity(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS permission_abac_entity_relation (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    parent_table VARCHAR(128) NOT NULL,
    parent_field VARCHAR(128) NOT NULL,
    child_table VARCHAR(128) NOT NULL,
    child_field VARCHAR(128) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_abac_relation_child (child_table),
    KEY idx_abac_relation_parent (parent_table)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS abac_row_rule (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT UNSIGNED NOT NULL,
  package_id BIGINT UNSIGNED NOT NULL,
  entity_id BIGINT UNSIGNED NOT NULL,
  parent_mode VARCHAR(16) NOT NULL DEFAULT 'NONE',
  self_mode VARCHAR(16) NOT NULL DEFAULT 'NONE',
  child_mode VARCHAR(16) NOT NULL DEFAULT 'NONE',
  ownership_field VARCHAR(64) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_abac_row_rule (tenant_id, package_id, entity_id),
  CONSTRAINT fk_abac_row_rule_package FOREIGN KEY (package_id) REFERENCES abac_package(id) ON DELETE CASCADE,
  CONSTRAINT fk_abac_row_rule_entity FOREIGN KEY (entity_id) REFERENCES permission_abac_entity(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
