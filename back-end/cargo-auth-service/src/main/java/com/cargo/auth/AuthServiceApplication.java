package com.cargo.auth;

import com.cargo.common.time.BusinessTime;
import com.cargo.auth.config.JwtProperties;
import com.cargo.auth.config.InternalServiceProperties;
import com.cargo.auth.config.PermissionServiceProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * CarGo 认证服务启动入口
 *
 * 启动前固定平台业务时区，随后装配账号认证、JWT、会话撤销、内部用户接口和
 * 审计 Outbox 定时发布组件。组件扫描边界限定在 com.cargo.auth。
 */
@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({
        JwtProperties.class,
        InternalServiceProperties.class,
        PermissionServiceProperties.class
})
public class AuthServiceApplication {
    /** 启动认证服务 Spring 容器 */
    public static void main(String[] args) {
        BusinessTime.forceDefaultZone();
        SpringApplication.run(AuthServiceApplication.class, args);
    }
}
