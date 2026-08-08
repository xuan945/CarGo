-- 扫描源只保留名称、连接、目标 schema 与凭据引用
ALTER TABLE permission_schema_source
  ADD COLUMN schema_name VARCHAR(128) NULL AFTER jdbc_url;

UPDATE permission_schema_source
SET schema_name = JSON_UNQUOTE(JSON_EXTRACT(allowed_schemas_json, '$[0]'));

ALTER TABLE permission_schema_source
  MODIFY COLUMN schema_name VARCHAR(128) NOT NULL,
  DROP INDEX uk_schema_source_name,
  ADD UNIQUE KEY uk_schema_source_name (source_name),
  DROP COLUMN owner_service,
  DROP COLUMN database_name,
  DROP COLUMN allowed_schemas_json,
  DROP COLUMN status,
  DROP COLUMN last_scanned_at;

-- 扫描结果规范化为 scanId 下的表与字段，字段仅保存敏感级别
CREATE TABLE permission_schema_scan_table (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  scan_id BIGINT UNSIGNED NOT NULL,
  table_name VARCHAR(128) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_schema_scan_table (scan_id, table_name),
  KEY idx_schema_scan_table_scan (scan_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE permission_schema_scan_field (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  scan_table_id BIGINT UNSIGNED NOT NULL,
  field_name VARCHAR(128) NOT NULL,
  sensitivity_level VARCHAR(32) NOT NULL DEFAULT 'NORMAL',
  PRIMARY KEY (id),
  UNIQUE KEY uk_schema_scan_field (scan_table_id, field_name),
  KEY idx_schema_scan_field_table (scan_table_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 将已有 JSON 扫描结果迁入简化结果表，避免丢失已有 scanId
INSERT IGNORE INTO permission_schema_scan_table (scan_id, table_name)
SELECT scan.id, scanned_table.table_name
FROM permission_schema_scan scan
CROSS JOIN JSON_TABLE(
  scan.discovered_json,
  '$.tables[*]' COLUMNS (table_name VARCHAR(128) PATH '$.tableName')
) scanned_table
WHERE scan.discovered_json IS NOT NULL;

INSERT IGNORE INTO permission_schema_scan_field (scan_table_id, field_name, sensitivity_level)
SELECT stored_table.id, scanned_field.field_name, 'NORMAL'
FROM permission_schema_scan scan
CROSS JOIN JSON_TABLE(
  scan.discovered_json,
  '$.tables[*]' COLUMNS (
    table_name VARCHAR(128) PATH '$.tableName',
    NESTED PATH '$.columns[*]' COLUMNS (field_name VARCHAR(128) PATH '$.COLUMN_NAME')
  )
) scanned_field
JOIN permission_schema_scan_table stored_table
  ON stored_table.scan_id = scan.id
 AND stored_table.table_name = scanned_field.table_name
WHERE scan.discovered_json IS NOT NULL;

UPDATE permission_schema_scan
SET started_at = COALESCE(started_at, created_at);

ALTER TABLE permission_schema_scan
  MODIFY COLUMN started_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  DROP INDEX uk_schema_scan_no,
  DROP INDEX uk_schema_scan_running_source,
  DROP COLUMN scan_no,
  DROP COLUMN running_source_id,
  DROP COLUMN catalog_version,
  DROP COLUMN scan_mode,
  DROP COLUMN schema_checksum,
  DROP COLUMN discovered_json,
  DROP COLUMN diff_json;
