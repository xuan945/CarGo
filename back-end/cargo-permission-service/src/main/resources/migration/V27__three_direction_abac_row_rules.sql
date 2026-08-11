CREATE TABLE IF NOT EXISTS permission_abac_capability (
  capability_code VARCHAR(40) NOT NULL,
  capability_type VARCHAR(20) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  PRIMARY KEY (capability_code),
  KEY idx_abac_capability_type (capability_type, status, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO permission_abac_capability(capability_code, capability_type, sort_order, status) VALUES
  ('PARENT_ALL', 'ROW', 10, 'ACTIVE'),
  ('PARENT_USER', 'ROW', 20, 'ACTIVE'),
  ('SELF_ALL', 'ROW', 30, 'ACTIVE'),
  ('SELF_USER', 'ROW', 40, 'ACTIVE'),
  ('CHILD_ALL', 'ROW', 50, 'ACTIVE'),
  ('CHILD_USER', 'ROW', 60, 'ACTIVE'),
  ('TRUSTED_NETWORK', 'COLUMN', 10, 'ACTIVE'),
  ('TIME_RANGE', 'COLUMN', 20, 'ACTIVE'),
  ('DEVICE_TYPE', 'COLUMN', 30, 'ACTIVE'),
  ('BROWSER', 'COLUMN', 40, 'ACTIVE')
ON DUPLICATE KEY UPDATE capability_type=VALUES(capability_type),sort_order=VALUES(sort_order),status=VALUES(status);

CREATE TABLE abac_row_rule_v27 (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tenant_id BIGINT UNSIGNED NOT NULL,
  package_id BIGINT UNSIGNED NOT NULL,
  entity_id BIGINT UNSIGNED NOT NULL,
  parent_mode VARCHAR(16) NOT NULL DEFAULT 'NONE',
  self_mode VARCHAR(16) NOT NULL DEFAULT 'NONE',
  child_mode VARCHAR(16) NOT NULL DEFAULT 'NONE',
  ownership_field VARCHAR(64) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_abac_row_rule (tenant_id, package_id, entity_id),
  CONSTRAINT fk_abac_row_rule_v27_package FOREIGN KEY (package_id) REFERENCES abac_package(id) ON DELETE CASCADE,
  CONSTRAINT fk_abac_row_rule_v27_entity FOREIGN KEY (entity_id) REFERENCES permission_abac_entity(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO abac_row_rule_v27(id,tenant_id,package_id,entity_id,parent_mode,self_mode,child_mode,ownership_field)
SELECT id,tenant_id,package_id,entity_id,
       CASE WHEN parent_visible=1 THEN 'ALL' ELSE 'NONE' END,
       CASE WHEN scope_type IN ('SAME_ORGANIZATION_USER','SAME_OR_DESCENDANT_ORGANIZATION_USER') THEN 'USER' ELSE 'ALL' END,
       CASE scope_type
         WHEN 'SAME_OR_DESCENDANT_ORGANIZATION_USER' THEN 'USER'
         WHEN 'SAME_OR_DESCENDANT_ORGANIZATION' THEN 'ALL'
         ELSE 'NONE'
       END,
       CASE WHEN scope_type IN ('SAME_ORGANIZATION_USER','SAME_OR_DESCENDANT_ORGANIZATION_USER')
            THEN COALESCE(scope_field,user_field) ELSE NULL END
FROM abac_row_rule;

DROP TABLE abac_row_rule;
RENAME TABLE abac_row_rule_v27 TO abac_row_rule;
ALTER TABLE abac_row_rule
  DROP FOREIGN KEY fk_abac_row_rule_v27_package,
  DROP FOREIGN KEY fk_abac_row_rule_v27_entity,
  ADD CONSTRAINT fk_abac_row_rule_package FOREIGN KEY (package_id) REFERENCES abac_package(id) ON DELETE CASCADE,
  ADD CONSTRAINT fk_abac_row_rule_entity FOREIGN KEY (entity_id) REFERENCES permission_abac_entity(id);
