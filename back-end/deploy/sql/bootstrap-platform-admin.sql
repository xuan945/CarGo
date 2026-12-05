-- 在已存在的 admin 账号基础上补齐平台身份，不创建或重置密码
-- 保留普通租户，不假定平台租户或根组织必须使用 ID=1
SET NAMES utf8mb4;
START TRANSACTION;

INSERT INTO tenant (tenant_code, name, tenant_type, status)
SELECT 'platform-overview', '平台总览', 'PLATFORM_OVERVIEW', 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM tenant WHERE tenant_code='platform-overview');
SET @platform_tenant_id = (
  SELECT id FROM tenant WHERE tenant_code='platform-overview'
    AND tenant_type='PLATFORM_OVERVIEW' AND status='ACTIVE' AND deleted_at IS NULL
);

-- 根组织先取得数据库分配的主键，再回填自身组织范围和物化路径
INSERT INTO organization (
  tenant_id, organization_id, owner_user_id, parent_id, path, org_type, name, status
)
SELECT @platform_tenant_id, 0, 1, NULL, '/', 'GROUP', '平台总览', 'ACTIVE'
WHERE NOT EXISTS (
  SELECT 1 FROM organization WHERE tenant_id=@platform_tenant_id AND parent_id IS NULL
);
SET @platform_root_id = (
  SELECT id FROM organization WHERE tenant_id=@platform_tenant_id
    AND parent_id IS NULL AND status='ACTIVE' AND deleted_at IS NULL
);
UPDATE organization
SET organization_id=id, path=CONCAT('/', id, '/')
WHERE id=@platform_root_id AND organization_id=0;

INSERT INTO organization_user_membership (
  tenant_id, organization_id, owner_user_id, user_id, status
)
SELECT @platform_tenant_id, @platform_root_id, 1, 1, 'ACTIVE'
WHERE NOT EXISTS (
  SELECT 1 FROM organization_user_membership WHERE tenant_id=@platform_tenant_id AND user_id=1
);

INSERT INTO user_tenant_membership (user_id, tenant_id, status, is_default)
SELECT 1, @platform_tenant_id, 'ACTIVE', 1
WHERE NOT EXISTS (
  SELECT 1 FROM user_tenant_membership WHERE user_id=1 AND tenant_id=@platform_tenant_id
);

INSERT INTO role (tenant_id, code, name, description, scope_type, scope_level, is_builtin, status)
SELECT NULL, 'PLATFORM_SUPER_ADMIN', '平台超级管理员', '系统内置平台管理角色', 'TENANT', 'PLATFORM', 1, 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM role WHERE tenant_id IS NULL AND code='PLATFORM_SUPER_ADMIN');

-- 租户开通接口依赖此平台角色模板，但不将其绑定给任意普通用户
INSERT INTO role (tenant_id, code, name, description, scope_type, scope_level, is_builtin, status)
SELECT NULL, 'TENANT_SUPER_ADMIN', '租户超级管理员', '新租户管理员角色模板', 'TENANT', 'PLATFORM', 1, 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM role WHERE tenant_id IS NULL AND code='TENANT_SUPER_ADMIN');

INSERT INTO tenant_role_binding (tenant_id, user_id, organization_id, role_id, status)
SELECT @platform_tenant_id, 1, @platform_root_id, r.id, 'ACTIVE'
FROM role r
WHERE r.tenant_id IS NULL AND r.code='PLATFORM_SUPER_ADMIN'
  AND r.scope_level='PLATFORM' AND r.status='ACTIVE' AND r.deleted_at IS NULL
  AND NOT EXISTS (
    SELECT 1 FROM tenant_role_binding b
    WHERE b.tenant_id=@platform_tenant_id AND b.user_id=1
      AND b.organization_id=@platform_root_id AND b.role_id=r.id
  );

COMMIT;

-- 不返回任何密码或令牌，仅输出初始化结果
SELECT u.id, u.username, m.tenant_id, t.tenant_type, m.is_default, r.code AS role_code
FROM user_account u
JOIN user_tenant_membership m ON m.user_id=u.id
JOIN tenant t ON t.id=m.tenant_id
JOIN tenant_role_binding b ON b.user_id=u.id AND b.tenant_id=t.id
JOIN role r ON r.id=b.role_id
WHERE u.id=1 AND t.id=@platform_tenant_id;
