package com.cargo.auth.token;

/** JWT 中认证服务需要的最小声明；权限和组织关系不放入令牌，须由下游服务实时复核。 */
public record TokenClaims(
        long userId,
        long tenantId,
        String username,
        String type,
        String tokenId,
        long tokenVersion
) { }
