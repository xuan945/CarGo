package com.cargo.vehicle;

import com.cargo.common.time.BusinessTime;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;
import com.cargo.vehicle.config.JwtProperties;
import com.cargo.vehicle.config.PermissionServiceProperties;
import com.cargo.vehicle.config.OrganizationServiceProperties;
import com.cargo.vehicle.config.InternalServiceProperties;

/** 车辆服务启动入口，承载新车、二手车车源及内嵌检测报告领域 */
@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({JwtProperties.class, PermissionServiceProperties.class, OrganizationServiceProperties.class, InternalServiceProperties.class})
public class VehicleServiceApplication {
    /** 启动车辆服务 */
    public static void main(String[] args) {
        BusinessTime.forceDefaultZone();
        SpringApplication.run(VehicleServiceApplication.class, args);
    }
}
