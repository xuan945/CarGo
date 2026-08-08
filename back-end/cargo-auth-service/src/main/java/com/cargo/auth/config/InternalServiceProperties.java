package com.cargo.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 认证服务内部接口配置。
 *
 * internalToken：受信服务调用内部账号查询接口时携带的共享令牌，不可暴露给浏览器客户端。
 */
@ConfigurationProperties(prefix = "cargo.auth.internal")
public record InternalServiceProperties(
        String token
) { }
