package com.cargo.organization.entity;

/**
 * 组织实体，对应数据库表 organization。
 *
 * 表示同一租户内的集团、区域、子公司或门店节点，并通过 path 支持组织树查询。
 *
 * - id：组织主键，对应 organization.id。
 * - tenantId：所属租户，对应 organization.tenant_id。
 * - organizationId：组织自身 ID，对应 organization.organization_id；创建后与 id 一致。
 * - ownerUserId：创建责任人，对应 organization.owner_user_id；用于 SELF 数据范围。
 * - parentId：父组织 ID，对应 organization.parent_id；根组织为 null。
 * - path：物化路径，对应 organization.path，例如 /1/5/。
 * - orgType：组织类型，对应 organization.org_type。
 *   枚举值：CLUSTER（集团）、REGION（区域）、SUBSIDIARY（子公司）、STORE（门店）、GROUP（组）。
 * - storeBusinessType：门店业务类型，对应 organization.store_business_type。
 *   枚举值：NEW_CAR（新车门店）、PRE_OWNED（二手车门店）；非 STORE 为 null。
 * - name：组织名称，对应 organization.name。
 * - status：组织状态，对应 organization.status。
 *   枚举值：ACTIVE（启用）、DISABLED（停用）。
 * - version：乐观锁版本，对应 organization.version。
 */
public class Organization {
    private long id;
    private long tenantId;
    private long organizationId;
    private long ownerUserId;
    private Long parentId;
    private String path;
    private String orgType;
    private String storeBusinessType;
    private String name;
    private String status;
    private long version;

    public Organization() {
    }

    public Organization(long id, long tenantId, Long parentId, String path, String orgType, String name, String status, long version) {
        this(id, tenantId, id, 0L, parentId, path, orgType, null, name, status, version);
    }

    public Organization(
            long id,
            long tenantId,
            long organizationId,
            long ownerUserId,
            Long parentId,
            String path,
            String orgType,
            String storeBusinessType,
            String name,
            String status,
            long version
    ) {
        this.id = id;
        this.tenantId = tenantId;
        this.organizationId = organizationId;
        this.ownerUserId = ownerUserId;
        this.parentId = parentId;
        this.path = path;
        this.orgType = orgType;
        this.storeBusinessType = storeBusinessType;
        this.name = name;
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
    public Long getParentId() { return parentId; }
    public void setParentId(Long parentId) { this.parentId = parentId; }
    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }
    public String getOrgType() { return orgType; }
    public void setOrgType(String orgType) { this.orgType = orgType; }
    public String getStoreBusinessType() { return storeBusinessType; }
    public void setStoreBusinessType(String storeBusinessType) { this.storeBusinessType = storeBusinessType; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public long getVersion() { return version; }
    public void setVersion(long version) { this.version = version; }
}
