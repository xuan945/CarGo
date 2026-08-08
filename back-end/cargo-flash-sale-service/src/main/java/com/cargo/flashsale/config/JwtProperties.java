package com.cargo.flashsale.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 认证服务共享 JWT 验签配置 */
@ConfigurationProperties(prefix="cargo.auth.jwt")
public record JwtProperties(String issuer,String secret) { }
