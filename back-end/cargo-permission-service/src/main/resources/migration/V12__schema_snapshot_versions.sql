-- 已确认的结构快照拆分为快照、表和字段三层；历史单表数据不迁移
DROP TABLE IF EXISTS permission_schema_scan;

CREATE TABLE permission_schema_snapshot (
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

CREATE TABLE permission_schema_snapshot_table (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  snapshot_id VARCHAR(64) NOT NULL,
  table_name VARCHAR(128) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_schema_snapshot_table (snapshot_id, table_name),
  CONSTRAINT fk_schema_snapshot_table_snapshot FOREIGN KEY (snapshot_id)
    REFERENCES permission_schema_snapshot(snapshot_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE permission_schema_snapshot_field (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  snapshot_table_id BIGINT UNSIGNED NOT NULL,
  field_name VARCHAR(128) NOT NULL,
  sensitivity_level VARCHAR(32) NOT NULL DEFAULT 'NO_MASKING',
  PRIMARY KEY (id),
  UNIQUE KEY uk_schema_snapshot_field (snapshot_table_id, field_name),
  CONSTRAINT fk_schema_snapshot_field_table FOREIGN KEY (snapshot_table_id)
    REFERENCES permission_schema_snapshot_table(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 租户 ABAC 权限包必须固定引用一个平台确认的快照版本
ALTER TABLE abac_package
  ADD COLUMN schema_snapshot_id VARCHAR(64) NULL AFTER description;

