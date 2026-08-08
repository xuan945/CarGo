package com.cargo.vehicle.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 车辆服务调用权限中心的内部地址和服务身份令牌配置 */
@ConfigurationProperties(prefix = "cargo.permission")
public record PermissionServiceProperties(String baseUrl, String internalToken) { }
