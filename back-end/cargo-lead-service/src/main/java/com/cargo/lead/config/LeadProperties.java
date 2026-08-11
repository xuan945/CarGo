package com.cargo.lead.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 线索服务受信内部调用配置。 */
@ConfigurationProperties(prefix = "cargo.lead")
    public record LeadProperties(
        String vehicleBaseUrl,
        String vehicleInternalToken,
        String organizationBaseUrl,
        String organizationInternalToken,
        String permissionBaseUrl,
        String permissionInternalToken
) { }
