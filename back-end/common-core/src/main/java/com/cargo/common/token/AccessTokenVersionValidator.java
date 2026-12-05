package com.cargo.common.token;

import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * access token 即时下线工具
 *
 * 校验 Redis 中存储的版本与 JWT 声明的版本是否一致，不一致则拒绝访问。
 * 密码修改、登出全部设备或管理员强制下线时递增 Redis 版本即可立即撤销旧令牌。
 */
public final class AccessTokenVersionValidator {
    // 以用户 ID 分片保存当前版本，令牌本身不存入 Redis，降低缓存敏感数据量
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
        // 缓存缺失按撤销处理，宁可要求重新登录也不能让未知版本令牌继续访问
        String currentVersion = redisTemplate.opsForValue().get(TOKEN_VERSION_KEY_PREFIX + userId);
        if (currentVersion == null || !currentVersion.equals(String.valueOf(tokenVersion))) {
            throw new IllegalStateException("access token 已撤销");
        }
    }
}
