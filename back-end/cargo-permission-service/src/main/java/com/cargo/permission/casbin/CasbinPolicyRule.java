package com.cargo.permission.casbin;

/**
 * Casbin p 策略查询对象
 *
 * 从 role_permission 和 role 联表读取启用角色的授权规则，
 * 仅用于将 MySQL 数据加载到 jCasbin Model。
 */
public class CasbinPolicyRule {
    private Long tenantId;
    private String roleId;
    private String resourceType;
    private String action;
    private String scope;

    public Long getTenantId() {
        return tenantId;
    }

    public void setTenantId(Long tenantId) {
        this.tenantId = tenantId;
    }

    public String getRoleId() {
        return roleId;
    }

    public void setRoleId(String roleId) {
        this.roleId = roleId;
    }

    public String getResourceType() {
        return resourceType;
    }

    public void setResourceType(String resourceType) {
        this.resourceType = resourceType;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getScope() {
        return scope;
    }

    public void setScope(String scope) {
        this.scope = scope;
    }
}
