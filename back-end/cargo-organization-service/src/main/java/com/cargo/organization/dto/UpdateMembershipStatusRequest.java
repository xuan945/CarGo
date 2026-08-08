package com.cargo.organization.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 修改成员关系状态接口 PATCH /api/v1/memberships/{id}/status 的请求 DTO。
 *
 * 停用成员保留成员关系，恢复成员不自动恢复角色。本 DTO 不对应数据库表。
 *
 * - status：成员状态。
 *   枚举值：ACTIVE、INACTIVE。
 * - version：当前成员版本，必须与数据库一致。
 */
public record UpdateMembershipStatusRequest(
        @NotBlank(message = "成员状态不能为空") String status,
        @NotNull(message = "version不能为空") Long version
) { }
