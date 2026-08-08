package com.cargo.organization.dto;

/**
 * 添加和更新组织用户成员关系接口的响应 DTO。
 *
 * 返回组织成员关系。本 DTO 不对应数据库表。
 *
 * - membershipId：成员关系 ID，对应 organization_user_membership.id。
 * - organizationId：成员所属组织，对应 organization_user_membership.organization_id。
 * - userId：成员用户 ID，对应 organization_user_membership.user_id。
 * - status：成员关系状态，对应 organization_user_membership.status。
 *   枚举值：ACTIVE、INACTIVE。
 */
public record OrganizationMembershipResponse(
        long membershipId,
        long organizationId,
        long userId,
        String status
) { }
