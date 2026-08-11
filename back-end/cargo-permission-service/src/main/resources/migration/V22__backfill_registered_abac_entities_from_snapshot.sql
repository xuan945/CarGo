INSERT INTO permission_abac_entity (
    resource_type, owner_service, schema_name, table_name, primary_key_field,
    tenant_field, organization_field, user_fields_json, row_rule_visible,
    column_rule_visible, status
)
SELECT
    resource.resource_type,
    resource.owner_service,
    DATABASE(),
    snapshot_table.table_name,
    CASE WHEN SUM(snapshot_field.field_name = 'id') > 0 THEN 'id' ELSE MIN(snapshot_field.field_name) END,
    CASE WHEN SUM(snapshot_field.field_name = 'tenant_id') > 0 THEN 'tenant_id'
         WHEN SUM(snapshot_field.field_name = 'id') > 0 THEN 'id'
         ELSE MIN(snapshot_field.field_name) END,
    CASE WHEN SUM(snapshot_field.field_name = 'organization_id') > 0 THEN 'organization_id' ELSE NULL END,
    JSON_ARRAY(),
    CASE WHEN snapshot_table.row_rule_visible = 1 AND SUM(snapshot_field.field_name = 'tenant_id') > 0 THEN 1 ELSE 0 END,
    snapshot_table.column_rule_visible,
    'ACTIVE'
FROM permission_resource resource
JOIN permission_schema_snapshot_table snapshot_table
  ON snapshot_table.table_name = CASE
      WHEN resource.resource_type = 'flash_sale' THEN 'flash_sale_campaign'
      ELSE resource.resource_type
  END
JOIN permission_schema_snapshot latest_snapshot
  ON latest_snapshot.snapshot_id = snapshot_table.snapshot_id
JOIN permission_schema_snapshot_field snapshot_field
  ON snapshot_field.snapshot_table_id = snapshot_table.id
WHERE latest_snapshot.snapshot_version = (
    SELECT MAX(snapshot_version) FROM permission_schema_snapshot
)
  AND (snapshot_table.row_rule_visible = 1 OR snapshot_table.column_rule_visible = 1)
GROUP BY resource.resource_type, resource.owner_service, snapshot_table.id, snapshot_table.table_name,
         snapshot_table.row_rule_visible, snapshot_table.column_rule_visible
ON DUPLICATE KEY UPDATE
    owner_service = VALUES(owner_service),
    table_name = VALUES(table_name),
    primary_key_field = VALUES(primary_key_field),
    tenant_field = VALUES(tenant_field),
    organization_field = VALUES(organization_field),
    user_fields_json = VALUES(user_fields_json),
    row_rule_visible = VALUES(row_rule_visible),
    column_rule_visible = VALUES(column_rule_visible),
    status = VALUES(status);

INSERT INTO permission_abac_field (
    entity_id, field_name, data_type, column_comment, primary_key_flag,
    indexed_flag, default_mask_strategy, tenant_visible
)
SELECT
    entity.id,
    snapshot_field.field_name,
    'UNKNOWN',
    NULL,
    snapshot_field.field_name = entity.primary_key_field,
    snapshot_field.field_name = entity.primary_key_field,
    CASE snapshot_field.sensitivity_level
        WHEN 'PARTIAL_MASKING' THEN 'PARTIAL_MASK'
        WHEN 'FULL_MASKING' THEN 'FULL_MASK'
        ELSE 'NONE'
    END,
    1
FROM permission_resource resource
JOIN permission_schema_snapshot_table snapshot_table
  ON snapshot_table.table_name = CASE
      WHEN resource.resource_type = 'flash_sale' THEN 'flash_sale_campaign'
      ELSE resource.resource_type
  END
JOIN permission_schema_snapshot latest_snapshot
  ON latest_snapshot.snapshot_id = snapshot_table.snapshot_id
JOIN permission_schema_snapshot_field snapshot_field
  ON snapshot_field.snapshot_table_id = snapshot_table.id
JOIN permission_abac_entity entity
  ON entity.resource_type = resource.resource_type
WHERE latest_snapshot.snapshot_version = (
    SELECT MAX(snapshot_version) FROM permission_schema_snapshot
)
  AND (snapshot_table.row_rule_visible = 1 OR snapshot_table.column_rule_visible = 1)
ON DUPLICATE KEY UPDATE
    default_mask_strategy = VALUES(default_mask_strategy),
    tenant_visible = VALUES(tenant_visible);
