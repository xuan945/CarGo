package com.cargo.organization.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 组织服务调用认证服务内部接口所需的配置。
 *
 * baseUrl：认证服务内部地址。
 * token：受信服务共享令牌，不可下发给客户端。
 */
@ConfigurationProperties(prefix = "cargo.auth.internal")
public record AuthServiceProperties(
        String baseUrl,
        String token
) { }
