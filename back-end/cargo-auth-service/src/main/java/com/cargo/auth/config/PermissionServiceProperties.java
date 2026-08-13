package com.cargo.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 认证服务查询权限中心角色身份时使用的受信连接配置。 */
@ConfigurationProperties(prefix = "cargo.auth.permission")
public record PermissionServiceProperties(
        String baseUrl,
        String internalToken
) {}
