package com.cargo.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cargo.auth.jwt")
/**
 * 认证令牌配置，来自 application.yml 或部署环境变量。
 *
 * 密钥绝不能提交到仓库。启动时令牌服务会拒绝长度不足 32 字符的密钥，避免误用开发默认值。
 */
public class JwtProperties {
    private String issuer = "cargo-auth-service";
    private String secret;
    private long accessTokenTtlSeconds = 7200;
    private long refreshTokenTtlSeconds = 604800;
    public String getIssuer() { return issuer; }
    public void setIssuer(String issuer) { this.issuer = issuer; }
    public String getSecret() { return secret; }
    public void setSecret(String secret) { this.secret = secret; }
    public long getAccessTokenTtlSeconds() { return accessTokenTtlSeconds; }
    public void setAccessTokenTtlSeconds(long value) { this.accessTokenTtlSeconds = value; }
    public long getRefreshTokenTtlSeconds() { return refreshTokenTtlSeconds; }
    public void setRefreshTokenTtlSeconds(long value) { this.refreshTokenTtlSeconds = value; }
}
