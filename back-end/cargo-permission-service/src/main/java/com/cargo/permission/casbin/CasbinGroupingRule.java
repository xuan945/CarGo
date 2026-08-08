package com.cargo.permission.casbin;

/**
 * Casbin g 角色关系查询对象
 *
 * 从 tenant_role_binding 和 role 联表读取用户在组织上下文中的启用角色，
 * 仅用于将 MySQL 关系投影加载到 jCasbin Model。
 */
public class CasbinGroupingRule {
    private Long tenantId;
    private String userId;
    private String roleId;
    private String organizationId;

    public Long getTenantId() {
        return tenantId;
    }

    public void setTenantId(Long tenantId) {
        this.tenantId = tenantId;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getRoleId() {
        return roleId;
    }

    public void setRoleId(String roleId) {
        this.roleId = roleId;
    }

    public String getOrganizationId() {
        return organizationId;
    }

    public void setOrganizationId(String organizationId) {
        this.organizationId = organizationId;
    }
}
