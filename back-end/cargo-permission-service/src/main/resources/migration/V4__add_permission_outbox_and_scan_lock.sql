ALTER TABLE permission_schema_scan
  ADD COLUMN running_source_id BIGINT UNSIGNED NULL AFTER source_id,
  ADD UNIQUE KEY uk_schema_scan_running_source (running_source_id);

UPDATE permission_schema_scan
SET status = 'FAILED',
    error_message = '服务升级中断了未完成扫描，请重新发起',
    finished_at = CURRENT_TIMESTAMP(3)
WHERE status = 'RUNNING';

CREATE TABLE IF NOT EXISTS permission_outbox_event (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  event_id VARCHAR(64) NOT NULL,
  event_type VARCHAR(32) NOT NULL,
  tenant_id BIGINT UNSIGNED NOT NULL,
  actor_user_id BIGINT UNSIGNED NULL,
  action VARCHAR(128) NULL,
  resource_type VARCHAR(64) NULL,
  resource_id VARCHAR(128) NULL,
  request_id VARCHAR(64) NULL,
  outcome VARCHAR(20) NULL,
  catalog_version BIGINT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'NEW',
  retry_count INT NOT NULL DEFAULT 0,
  last_error VARCHAR(512) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  published_at DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_permission_outbox_event (event_id),
  KEY idx_permission_outbox_status (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
