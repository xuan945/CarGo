package com.cargo.organization.entity;

/**
 * 组织用户成员关系实体，对应数据库表 organization_user_membership。
 *
 * 记录用户加入某个组织的关系；一个用户可以加入多个组织。
 *
 * - id：成员关系主键，对应 organization_user_membership.id。
 * - tenantId：所属租户，对应 organization_user_membership.tenant_id。
 * - organizationId：所属组织，对应 organization_user_membership.organization_id。
 * - ownerUserId：创建该关系的责任人，对应 organization_user_membership.owner_user_id。
 * - userId：用户账号 ID，对应 organization_user_membership.user_id。
 * - status：成员关系状态，对应 organization_user_membership.status。
 *   枚举值：ACTIVE（有效成员）、INACTIVE（停用成员）。
 * - version：乐观锁版本，对应 organization_user_membership.version。
 */
public class OrganizationUserMembership {
    private long id;
    private long tenantId;
    private long organizationId;
    private long ownerUserId;
    private long userId;
    private String status;
    private long version;

    public OrganizationUserMembership() {
    }

    public OrganizationUserMembership(long id, long organizationId, long userId, String status, long version) {
        this(id, 0L, organizationId, 0L, userId, status, version);
    }

    public OrganizationUserMembership(
            long id,
            long tenantId,
            long organizationId,
            long ownerUserId,
            long userId,
            String status,
            long version
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.organizationId = organizationId;
        this.ownerUserId = ownerUserId;
        this.userId = userId;
        this.status = status;
        this.version = version;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getTenantId() { return tenantId; }
    public void setTenantId(long tenantId) { this.tenantId = tenantId; }
    public long getOrganizationId() { return organizationId; }
    public void setOrganizationId(long organizationId) { this.organizationId = organizationId; }
    public long getOwnerUserId() { return ownerUserId; }
    public void setOwnerUserId(long ownerUserId) { this.ownerUserId = ownerUserId; }
    public long getUserId() { return userId; }
    public void setUserId(long userId) { this.userId = userId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public long getVersion() { return version; }
    public void setVersion(long version) { this.version = version; }
}
