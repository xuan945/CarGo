package com.cargo.organization.dto;

import java.util.List;

/**
 * 组织成员关系分页查询接口 GET /api/v1/organizations/{id}/memberships 的响应 DTO。
 *
 * 返回当前页成员关系与分页元数据。本 DTO 不对应数据库表。
 *
 * - page：当前页码，从 1 开始。
 * - pageSize：每页记录数。
 * - total：符合筛选条件的成员总数。
 * - items：当前页成员及其角色。
 */
public record OrganizationMembershipPageResponse(
        int page,
        int pageSize,
        long total,
        List<OrganizationMembershipResponse> items
) { }
