package com.cargo.organization.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * 组织树查询接口 GET /api/v1/organizations/tree 的响应 DTO。
 *
 * 将扁平 organization 表记录组织为树形 JSON，不直接对应数据库表。
 *
 * - id：组织 ID，对应 organization.id。
 * - parentId：父组织 ID，对应 organization.parent_id；根节点为 null。
 * - orgType：组织类型，对应 organization.org_type。
 *   枚举值：CLUSTER、REGION、SUBSIDIARY、STORE、GROUP。
 * - name：组织名称，对应 organization.name。
 * - status：组织状态，对应 organization.status。
 *   枚举值：ACTIVE、DISABLED。
 * - children：当前节点的直接子组织列表。
 */
public class OrganizationTreeNode {
    private final long id;
    private final Long parentId;
    private final String orgType;
    private final String name;
    private final String status;
    private final String storeBusinessType;
    private final long version;
    private final List<OrganizationTreeNode> children = new ArrayList<>();

    public OrganizationTreeNode(long id, Long parentId, String orgType, String name, String status, String storeBusinessType, long version) {
        this.id = id;
        this.parentId = parentId;
        this.orgType = orgType;
        this.name = name;
        this.status = status;
        this.storeBusinessType = storeBusinessType;
        this.version = version;
    }

    public long getId() {
        return id;
    }

    public Long getParentId() {
        return parentId;
    }

    public String getOrgType() {
        return orgType;
    }

    public String getName() {
        return name;
    }

    public String getStatus() {
        return status;
    }

    public String getStoreBusinessType() { return storeBusinessType; }

    public long getVersion() { return version; }

    public List<OrganizationTreeNode> getChildren() {
        return children;
    }
}
