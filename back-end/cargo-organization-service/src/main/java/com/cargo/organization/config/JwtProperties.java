package com.cargo.organization.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * access token 校验配置。
 *
 * 读取认证服务与组织服务共享的 JWT 签发者和 HMAC 密钥。
 *
 * - issuer：允许的 JWT 签发服务名称。
 * - secret：HMAC-SHA256 校验密钥，开发阶段使用配置默认值，部署时可由环境变量覆盖。
 */
@ConfigurationProperties(prefix = "cargo.auth.jwt")
public class JwtProperties {
    private String issuer = "cargo-auth-service";
    private String secret;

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
}
