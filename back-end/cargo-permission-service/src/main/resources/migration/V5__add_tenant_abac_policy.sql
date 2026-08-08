-- 每个租户独立维护 ABAC 属性、行级范围和列级脱敏规则快照
CREATE TABLE IF NOT EXISTS tenant_abac_policy (
  tenant_id BIGINT UNSIGNED NOT NULL,
  selected_attributes_json JSON NOT NULL,
  row_policies_json JSON NOT NULL,
  column_policies_json JSON NOT NULL,
  version BIGINT NOT NULL DEFAULT 0,
  created_by BIGINT UNSIGNED NOT NULL,
  updated_by BIGINT UNSIGNED NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
