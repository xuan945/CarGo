ALTER TABLE organization_user_membership
    ADD KEY idx_membership_organization (organization_id),
    DROP INDEX uk_org_user,
    ADD UNIQUE KEY uk_tenant_user_membership (tenant_id, user_id);
