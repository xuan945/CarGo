package com.cargo.organization.entity;

/** 租户实体，对应 organization 服务的 tenant 表。 */
public class Tenant {
    private long id;
    private String tenantCode;
    private String name;
    private String tenantType;
    private String status;

    public Tenant(long id, String tenantCode, String name, String tenantType, String status) {
        this.id = id; this.tenantCode = tenantCode; this.name = name; this.tenantType = tenantType; this.status = status;
    }
    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getTenantCode() { return tenantCode; }
    public String getName() { return name; }
    public String getTenantType() { return tenantType; }
    public String getStatus() { return status; }
}
