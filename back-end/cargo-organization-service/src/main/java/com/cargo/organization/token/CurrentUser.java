package com.cargo.organization.token;

/**
 * 当前 access token 解析出的用户身份。
 *
 * 在组织服务内传递经过签名校验的用户和租户信息，不包含密码或权限明细。
 *
 * - userId：JWT 的 sub 字段，对应 user_account.id。
 * - tenantId：JWT 的 tenantId 字段，用于所有组织数据的租户隔离。
 * - username：JWT 中的用户名，仅用于审计和展示。
 */
public record CurrentUser(
        long userId,
        long tenantId,
        String username
) { }
