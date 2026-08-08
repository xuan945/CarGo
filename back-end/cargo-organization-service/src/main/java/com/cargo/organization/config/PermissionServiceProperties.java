package com.cargo.organization.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 组织服务调用权限中心的配置。
 *
 * baseUrl：权限中心内部地址。
 * internalToken：与权限中心一致的受信服务共享令牌。
 */
@ConfigurationProperties(prefix = "cargo.permission")
public record PermissionServiceProperties(
        String baseUrl,
        String internalToken
) { }
