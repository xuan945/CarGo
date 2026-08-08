package com.cargo.organization.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 添加组织用户成员关系接口 POST /api/v1/organizations/{id}/memberships 的请求 DTO。
 *
 * 将已存在的用户账号加入指定组织。本 DTO 不对应数据库表。
 *
 * - userId：待加入组织的用户账号 ID。
 */
public record AddMembershipRequest(
        @NotNull(message = "用户ID不能为空") Long userId
) { }
