-- 平台超级管理员是系统平台角色：只在平台业务建模器展示，不能作为租户可分配角色。
INSERT INTO role (tenant_id, code, name, description, scope_type, scope_level, is_builtin, status)
SELECT NULL, 'PLATFORM_SUPER_ADMIN', '平台超级管理员', '系统内置平台管理角色，不向租户展示', 'TENANT', 'PLATFORM', 1, 'ACTIVE'
WHERE NOT EXISTS (
    SELECT 1 FROM role WHERE tenant_id IS NULL AND code = 'PLATFORM_SUPER_ADMIN' AND deleted_at IS NULL
);
