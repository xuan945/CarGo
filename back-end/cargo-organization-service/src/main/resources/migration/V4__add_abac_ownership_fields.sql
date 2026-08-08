-- 为组织和成员关系补齐 ABAC 固定归属字段
ALTER TABLE organization
    ADD COLUMN organization_id BIGINT UNSIGNED NOT NULL DEFAULT 0 AFTER tenant_id,
    ADD COLUMN owner_user_id BIGINT UNSIGNED NOT NULL DEFAULT 0 AFTER organization_id,
    ADD COLUMN store_business_type VARCHAR(20) NULL AFTER org_type,
    ADD KEY idx_tenant_parent_status (tenant_id, parent_id, status);

UPDATE organization
SET organization_id = id
WHERE organization_id = 0;

ALTER TABLE organization_user_membership
    ADD COLUMN tenant_id BIGINT UNSIGNED NOT NULL DEFAULT 0 AFTER id,
    ADD COLUMN owner_user_id BIGINT UNSIGNED NOT NULL DEFAULT 0 AFTER organization_id,
    ADD KEY idx_membership_tenant_organization (tenant_id, organization_id);

UPDATE organization_user_membership AS membership
JOIN organization AS organization_node ON organization_node.id = membership.organization_id
SET membership.tenant_id = organization_node.tenant_id
WHERE membership.tenant_id = 0;
