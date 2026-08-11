package com.cargo.organization;

import com.cargo.common.time.BusinessTime;
import com.cargo.organization.config.JwtProperties;
import com.cargo.organization.config.AuthServiceProperties;
import com.cargo.organization.config.InternalServiceProperties;
import com.cargo.organization.config.PermissionServiceProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 组织服务启动入口。
 *
 * 启动租户、组织、成员和角色管理服务，并加载 JWT 校验配置。
 */
@SpringBootApplication
@EnableConfigurationProperties({JwtProperties.class, AuthServiceProperties.class, PermissionServiceProperties.class, InternalServiceProperties.class})
@EnableScheduling
public class OrganizationServiceApplication {

    /**
     * 启动 Spring Boot 应用。
     * 初始化 Web、MyBatis 和组织服务组件。
     */
    public static void main(String[] args) {
        BusinessTime.forceDefaultZone();
        SpringApplication.run(OrganizationServiceApplication.class, args);
    }
}
