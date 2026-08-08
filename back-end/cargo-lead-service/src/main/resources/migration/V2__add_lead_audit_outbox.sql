CREATE TABLE IF NOT EXISTS lead_audit_outbox (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT, event_id VARCHAR(64) NOT NULL,
  tenant_id BIGINT UNSIGNED NOT NULL, actor_user_id BIGINT UNSIGNED NULL,
  lead_id BIGINT UNSIGNED NOT NULL, action VARCHAR(32) NOT NULL, request_id VARCHAR(64) NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'NEW', created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  published_at DATETIME(3) NULL, PRIMARY KEY(id), UNIQUE KEY uk_lead_audit_outbox_event(event_id),
  KEY idx_lead_audit_outbox(status,created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
