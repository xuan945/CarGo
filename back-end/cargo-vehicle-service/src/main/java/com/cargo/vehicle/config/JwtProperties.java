package com.cargo.vehicle.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 认证服务 JWT 校验配置，只接受部署环境注入的签名密钥 */
@ConfigurationProperties(prefix = "cargo.auth.jwt")
public record JwtProperties(String issuer, String secret) { }
