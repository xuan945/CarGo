ALTER TABLE tenant_sensitive_snapshot
    DROP INDEX uk_tenant_sensitive_version,
    DROP INDEX idx_tenant_sensitive_latest,
    ADD UNIQUE KEY uk_tenant_sensitive_current (tenant_id);
