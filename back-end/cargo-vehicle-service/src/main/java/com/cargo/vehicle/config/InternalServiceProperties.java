package com.cargo.vehicle.config;
import org.springframework.boot.context.properties.ConfigurationProperties;
/** 车辆服务受信内部查询接口令牌配置 */
@ConfigurationProperties(prefix="cargo.vehicle.internal") public record InternalServiceProperties(String token) { }
