package com.cargo.lead;

import com.cargo.common.time.BusinessTime;
import com.cargo.lead.config.JwtProperties;
import com.cargo.lead.config.LeadProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 线索与预约服务启动入口。 */
@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({LeadProperties.class, JwtProperties.class})
public class LeadServiceApplication {
    /** 启动线索服务。 */
    public static void main(String[] args) {
        BusinessTime.forceDefaultZone();
        SpringApplication.run(LeadServiceApplication.class, args);
    }
}
