package com.cargo.lead.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 线索隐私密钥和受信服务调用配置。 */
@ConfigurationProperties(prefix = "cargo.lead")
public record LeadProperties(
        String privacyKey,
        String mobileHashKey,
        String vehicleBaseUrl,
        String vehicleInternalToken,
        String organizationBaseUrl,
        String organizationInternalToken,
        String permissionBaseUrl,
        String permissionInternalToken
) { }
