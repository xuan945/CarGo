package com.cargo.permission.entity;

/**
 * 权限角色实体，对应权限中心数据库表 role。
 *
 * 承载平台内置角色与租户自定义角色，只有权限中心可以修改。
 *
 * - id：角色主键，对应 role.id。
 * - tenantId：所属租户；null 表示平台内置角色。
 * - code：角色编码，对应 role.code，创建后不可修改。
 * - name：角色名称，对应 role.name。
 * - description：角色说明，对应 role.description。
 * - scopeType：角色层级，对应 role.scope_level。枚举值：PLATFORM、TENANT。
 * - builtin：是否平台内置角色，对应 role.is_builtin。true 不允许删除。
 * - status：角色状态，对应 role.status。枚举值：ACTIVE、DISABLED。
 * - version：乐观锁版本，对应 role.version。
 */
public class PermissionRole {
    private long id;
    private Long tenantId;
    private String code;
    private String name;
    private String description;
    private String scopeType;
    private boolean builtin;
    private String status;
    private long version;

    public PermissionRole() { }

    public PermissionRole(long id, Long tenantId, String code, String name, String description,
                          String scopeType, boolean builtin, String status, long version) {
        this.id = id; this.tenantId = tenantId; this.code = code; this.name = name;
        this.description = description; this.scopeType = scopeType; this.builtin = builtin;
        this.status = status; this.version = version;
    }
    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getScopeType() { return scopeType; }
    public void setScopeType(String scopeType) { this.scopeType = scopeType; }
    public boolean isBuiltin() { return builtin; }
    public void setBuiltin(boolean builtin) { this.builtin = builtin; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public long getVersion() { return version; }
    public void setVersion(long version) { this.version = version; }
}
