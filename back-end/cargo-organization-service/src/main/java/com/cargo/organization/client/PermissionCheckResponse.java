package com.cargo.organization.client;

/**
 * 权限中心内部授权校验响应 DTO。
 *
 * - allowed：权限中心是否允许当前操作。
 * - reason：允许或拒绝的决策原因码。
 */
public record PermissionCheckResponse(
        boolean allowed,
        String reason
) { }
