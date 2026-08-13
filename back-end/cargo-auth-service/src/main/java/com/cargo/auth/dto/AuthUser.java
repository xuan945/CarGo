package com.cargo.auth.dto;

import java.util.List;

/**
 * 登录成功响应中附带的当前账号摘要 DTO。
 *
 * 向前端确认当前登录主体。该 DTO 由 UserAccount 转换而来，但不暴露密码哈希，
 * 不对应数据库表。
 *
 * - id：当前用户账号 ID，对应 user_account.id。
 * - username：当前用户登录名，对应 user_account.username。
 * - tenantId：当前激活的租户 ID；账号尚未加入租户时为 null。
 * - status：当前账号状态，对应 user_account.status；目前成功登录时固定为 ACTIVE。
 */
public record AuthUser(
        long id,
        String username,
        String fullName,
        Long tenantId,
        String status,
        boolean platformSuperAdmin,
        boolean tenantSuperAdmin,
        List<Long> tenantIds,
        List<TenantOption> tenants
) { }
