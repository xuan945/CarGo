package com.cargo.organization.config;
import org.springframework.boot.context.properties.ConfigurationProperties;
/** 组织服务受信内部接口令牌配置 */
@ConfigurationProperties(prefix="cargo.organization.internal")
public record InternalServiceProperties(
        String token
) { }
