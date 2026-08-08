ALTER TABLE permission_schema_snapshot_table
  ADD COLUMN tenant_visible TINYINT(1) NOT NULL DEFAULT 1 AFTER table_name;
