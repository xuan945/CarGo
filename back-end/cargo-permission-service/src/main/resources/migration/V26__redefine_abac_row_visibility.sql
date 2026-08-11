-- 行级范围改为站在数据行角度描述，并单独配置父组织是否可见
ALTER TABLE abac_row_rule
    ADD COLUMN parent_visible TINYINT(1) NOT NULL DEFAULT 0 AFTER scope_field;

-- 旧“所在组织”保持同组织可见；旧“组织及下级”实际表达父组织看下级数据
UPDATE abac_row_rule
SET parent_visible = CASE
        WHEN scope_type IN ('ORGANIZATION_AND_DESCENDANTS', 'TENANT') THEN 1
        ELSE 0
    END,
    scope_type = CASE scope_type
        WHEN 'USER' THEN 'SAME_ORGANIZATION_USER'
        WHEN 'TENANT' THEN 'SAME_OR_DESCENDANT_ORGANIZATION'
        ELSE 'SAME_ORGANIZATION'
    END;
