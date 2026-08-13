package com.cargo.organization.dto;

/**
 * 受信服务查询组织业务范围的响应 DTO
 *
 * 本 DTO 不对应数据库表。
 *
 * - organizationId：组织节点主键。
 * - tenantId：组织所属租户主键。
 * - orgType：组织类型。
 * - storeBusinessType：门店业务类型，非门店节点可为空。
 * - status：考虑祖先节点后的有效状态。
 */
public record InternalOrganizationScopeResponse(
        long organizationId,
        long tenantId,
        String orgType,
        String storeBusinessType,
        String status
) { }
