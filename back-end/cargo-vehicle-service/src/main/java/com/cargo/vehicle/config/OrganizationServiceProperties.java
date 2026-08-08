package com.cargo.vehicle.config;
import org.springframework.boot.context.properties.ConfigurationProperties;
/** 车辆服务调用组织内部范围接口的配置 */
@ConfigurationProperties(prefix="cargo.organization.internal") public record OrganizationServiceProperties(String baseUrl,String token) { }
