package com.cargo.permission;

import com.cargo.common.time.BusinessTime;
import com.cargo.permission.config.PermissionProperties;
import com.cargo.permission.config.JwtProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 权限中心服务启动入口。
 *
 * 权限中心是角色、策略、关系投影和授权决策的唯一写入方。
 * 组织、车辆等业务服务只能调用本服务校验权限或投递业务事实事件。
 */
@SpringBootApplication
@EnableConfigurationProperties({PermissionProperties.class, JwtProperties.class})
@EnableScheduling
public class PermissionServiceApplication {

    /**
     * 启动权限中心服务。
     * 初始化策略管理、授权校验和事件消费组件。
     */
    public static void main(String[] args) {
        BusinessTime.forceDefaultZone();
        SpringApplication.run(PermissionServiceApplication.class, args);
    }
}
