package com.cargo.auth;

import com.cargo.common.time.BusinessTime;
import com.cargo.auth.config.JwtProperties;
import com.cargo.auth.config.InternalServiceProperties;
import com.cargo.auth.config.PermissionServiceProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({JwtProperties.class, InternalServiceProperties.class, PermissionServiceProperties.class})
/** 认证服务启动入口；仅扫描 com.cargo.auth 下的认证领域组件。 */
public class AuthServiceApplication {
    public static void main(String[] args) {
        BusinessTime.forceDefaultZone();
        SpringApplication.run(AuthServiceApplication.class, args);
    }
}
