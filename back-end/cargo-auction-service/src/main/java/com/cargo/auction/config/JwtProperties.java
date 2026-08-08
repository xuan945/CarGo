package com.cargo.auction.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 认证服务 JWT 校验配置。 */
@ConfigurationProperties(prefix = "cargo.auth.jwt")
public record JwtProperties(String issuer, String secret) { }
