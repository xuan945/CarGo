package com.cargo.common.token;

import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * access token 即时下线工具
 *
 * 校验 Redis 中存储的 version 与令牌的是否一致，不一致则拒绝访问
 */
public final class AccessTokenVersionValidator {
    private static final String TOKEN_VERSION_KEY_PREFIX = "cargo:auth:token-version:";

    private AccessTokenVersionValidator() {
    }

    /**
     * 校验 JWT 携带的版本仍是用户当前有效版本
     */
    public static void requireCurrent(
            StringRedisTemplate redisTemplate,
            long userId,
            long tokenVersion
    ) {
        String currentVersion = redisTemplate.opsForValue().get(TOKEN_VERSION_KEY_PREFIX + userId);
        if (currentVersion == null || !currentVersion.equals(String.valueOf(tokenVersion))) {
            throw new IllegalStateException("access token 已撤销");
        }
    }
}
