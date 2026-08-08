ALTER TABLE platform_audit_log ADD COLUMN event_id VARCHAR(64) NOT NULL AFTER outcome;
ALTER TABLE platform_audit_log ADD UNIQUE KEY uk_platform_audit_event (event_id);
