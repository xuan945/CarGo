package com.cargo.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 认证令牌配置，来自 application.yml 或部署环境变量。
 *
 * - issuer：JWT 签发者，所有业务服务必须使用相同值校验。
 * - secret：HMAC-SHA256 密钥，必须至少 32 个字符。
 * - accessTokenTtlSeconds：访问令牌有效秒数。
 * - refreshTokenTtlSeconds：刷新令牌有效秒数。
 */
@ConfigurationProperties(prefix = "cargo.auth.jwt")
public class JwtProperties {
    private String issuer = "cargo-auth-service";
    private String secret;
    private long accessTokenTtlSeconds = 7200;
    private long refreshTokenTtlSeconds = 604800;
    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public long getAccessTokenTtlSeconds() {
        return accessTokenTtlSeconds;
    }

    public void setAccessTokenTtlSeconds(long accessTokenTtlSeconds) {
        this.accessTokenTtlSeconds = accessTokenTtlSeconds;
    }

    public long getRefreshTokenTtlSeconds() {
        return refreshTokenTtlSeconds;
    }

    public void setRefreshTokenTtlSeconds(long refreshTokenTtlSeconds) {
        this.refreshTokenTtlSeconds = refreshTokenTtlSeconds;
    }
}
