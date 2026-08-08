package com.cargo.auth.dto;

/**
 * GET /internal/users/{id}/status 受信账号状态响应 DTO
 *
 * 仅返回账号是否存在及是否启用，不对应数据库表，
 * 不包含密码、手机号或租户等其他信息。
 */
public record InternalUserStatusResponse(
        boolean exists,
        boolean active
) { }
