-- 按业务要求直接遗弃旧扫描源、扫描任务与拆分字段表，不迁移历史数据
DROP TABLE IF EXISTS permission_schema_source;
DROP TABLE IF EXISTS permission_schema_scan_field;
DROP TABLE IF EXISTS permission_schema_scan_table;
DROP TABLE IF EXISTS permission_schema_scan;

-- 每一行保存一个已确认快照中的一个字段
CREATE TABLE permission_schema_scan (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  snapshot_id VARCHAR(64) NOT NULL,
  table_name VARCHAR(128) NOT NULL,
  field_name VARCHAR(128) NOT NULL,
  sensitivity_level VARCHAR(32) NOT NULL DEFAULT 'NO_MASKING',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_schema_snapshot_field (snapshot_id, table_name, field_name),
  KEY idx_schema_snapshot (snapshot_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
