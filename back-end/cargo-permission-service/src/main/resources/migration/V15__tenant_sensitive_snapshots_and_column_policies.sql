-- 租户敏感字段保存独立版本；来源版本只用于追踪平台业务模型快照
CREATE TABLE IF NOT EXISTS tenant_sensitive_snapshot (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT UNSIGNED NOT NULL,
  snapshot_version INT UNSIGNED NOT NULL,
  source_snapshot_id VARCHAR(64) NOT NULL,
  created_by BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_tenant_sensitive_version (tenant_id, snapshot_version),
  KEY idx_tenant_sensitive_latest (tenant_id, id)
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

-- 列级条件按表配置；所有被选择的条件均通过时返回租户配置值，否则全部遮蔽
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
