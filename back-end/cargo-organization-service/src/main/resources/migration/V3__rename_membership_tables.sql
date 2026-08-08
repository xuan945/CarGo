-- 将历史成员关系表迁移为表达用户-组织关系的名称
RENAME TABLE organization_member TO organization_user_membership,
             member_role TO organization_membership_role;

-- 关系主键列使用完整的成员关系语义，避免与用户实体混淆
ALTER TABLE organization_membership_role
    RENAME COLUMN member_id TO organization_membership_id;

-- 重建外键，使约束名称与迁移后的表和列保持一致
ALTER TABLE organization_membership_role
    DROP FOREIGN KEY fk_member_role_member,
    DROP FOREIGN KEY fk_member_role_organization,
    ADD CONSTRAINT fk_organization_membership_role_membership
        FOREIGN KEY (organization_membership_id) REFERENCES organization_user_membership(id),
    ADD CONSTRAINT fk_organization_membership_role_organization
        FOREIGN KEY (organization_id) REFERENCES organization(id);
