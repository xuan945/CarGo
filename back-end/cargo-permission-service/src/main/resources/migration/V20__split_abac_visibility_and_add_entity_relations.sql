ALTER TABLE permission_abac_entity
    ADD COLUMN row_rule_visible TINYINT(1) NOT NULL DEFAULT 0 AFTER user_fields_json,
    ADD COLUMN column_rule_visible TINYINT(1) NOT NULL DEFAULT 0 AFTER row_rule_visible;

UPDATE permission_abac_entity
SET row_rule_visible = tenant_visible,
    column_rule_visible = tenant_visible;

ALTER TABLE permission_schema_snapshot_table
    ADD COLUMN row_rule_visible TINYINT(1) NOT NULL DEFAULT 0 AFTER table_name,
    ADD COLUMN column_rule_visible TINYINT(1) NOT NULL DEFAULT 0 AFTER row_rule_visible;

UPDATE permission_schema_snapshot_table
SET row_rule_visible = tenant_visible,
    column_rule_visible = tenant_visible;

CREATE TABLE IF NOT EXISTS permission_abac_entity_relation (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    parent_table VARCHAR(128) NOT NULL,
    parent_field VARCHAR(128) NOT NULL,
    child_table VARCHAR(128) NOT NULL,
    child_field VARCHAR(128) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_abac_relation_child (child_table),
    KEY idx_abac_relation_parent (parent_table)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
