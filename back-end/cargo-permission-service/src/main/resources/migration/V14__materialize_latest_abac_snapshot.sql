-- 将最新已确认结构快照中与业务资源同名、且具备直接租户字段的表投影为 ABAC 配置目录。
INSERT INTO permission_abac_entity(
  resource_type, owner_service, schema_name, table_name, primary_key_field,
  tenant_field, organization_field, user_fields_json, tenant_visible, status
)
SELECT
  resource.resource_type,
  resource.owner_service,
  DATABASE(),
  snapshot_table.table_name,
  'id',
  'tenant_id',
  CASE WHEN EXISTS (
    SELECT 1 FROM permission_schema_snapshot_field organization_field
    WHERE organization_field.snapshot_table_id=snapshot_table.id
      AND organization_field.field_name='organization_id'
  ) THEN 'organization_id' ELSE NULL END,
  JSON_ARRAY(),
  snapshot_table.tenant_visible,
  'ACTIVE'
FROM permission_resource resource
JOIN permission_schema_snapshot_table snapshot_table
  ON snapshot_table.table_name=resource.resource_type
WHERE snapshot_table.snapshot_id=(
  SELECT latest.snapshot_id FROM permission_schema_snapshot latest
  ORDER BY latest.snapshot_version DESC LIMIT 1
)
  AND snapshot_table.tenant_visible=1
  AND EXISTS (
    SELECT 1 FROM permission_schema_snapshot_field id_field
    WHERE id_field.snapshot_table_id=snapshot_table.id AND id_field.field_name='id'
  )
  AND EXISTS (
    SELECT 1 FROM permission_schema_snapshot_field tenant_field
    WHERE tenant_field.snapshot_table_id=snapshot_table.id AND tenant_field.field_name='tenant_id'
  )
ON DUPLICATE KEY UPDATE
  owner_service=VALUES(owner_service),
  schema_name=VALUES(schema_name),
  table_name=VALUES(table_name),
  primary_key_field=VALUES(primary_key_field),
  tenant_field=VALUES(tenant_field),
  organization_field=VALUES(organization_field),
  tenant_visible=VALUES(tenant_visible),
  status='ACTIVE';

INSERT INTO permission_abac_field(
  entity_id, field_name, data_type, column_comment, primary_key_flag,
  indexed_flag, sensitive_flag, default_mask_strategy, tenant_visible
)
SELECT
  entity.id,
  snapshot_field.field_name,
  'UNKNOWN',
  NULL,
  snapshot_field.field_name='id',
  snapshot_field.field_name='id',
  snapshot_field.sensitivity_level<>'NO_MASKING',
  CASE snapshot_field.sensitivity_level
    WHEN 'PARTIAL_MASKING' THEN 'PARTIAL_MASK'
    WHEN 'FULL_MASKING' THEN 'FULL_MASK'
    ELSE 'NONE'
  END,
  snapshot_table.tenant_visible
FROM permission_schema_snapshot_table snapshot_table
JOIN permission_schema_snapshot_field snapshot_field
  ON snapshot_field.snapshot_table_id=snapshot_table.id
JOIN permission_abac_entity entity
  ON entity.table_name=snapshot_table.table_name AND entity.schema_name=DATABASE()
WHERE snapshot_table.snapshot_id=(
  SELECT latest.snapshot_id FROM permission_schema_snapshot latest
  ORDER BY latest.snapshot_version DESC LIMIT 1
)
ON DUPLICATE KEY UPDATE
  sensitive_flag=VALUES(sensitive_flag),
  default_mask_strategy=VALUES(default_mask_strategy),
  tenant_visible=VALUES(tenant_visible);
