package com.cargo.flashsale.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 秒杀服务内部令牌和多级缓存配置 */
@ConfigurationProperties(prefix="cargo.flash-sale")
public record FlashSaleProperties(
        String internalToken,
        String permissionBaseUrl,
        String permissionInternalToken,
        String organizationBaseUrl,
        String organizationInternalToken,
        long localCacheSeconds,
        long redisCacheSeconds
) { }
