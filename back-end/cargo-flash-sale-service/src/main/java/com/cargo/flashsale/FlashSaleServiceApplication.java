package com.cargo.flashsale;

import com.cargo.common.time.BusinessTime;
import com.cargo.flashsale.config.FlashSaleProperties;
import com.cargo.flashsale.config.JwtProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/** 新车秒杀服务启动入口 */
@SpringBootApplication
@EnableConfigurationProperties({FlashSaleProperties.class,JwtProperties.class})
public class FlashSaleServiceApplication {
    public static void main(String[] args) {
        BusinessTime.forceDefaultZone();
        SpringApplication.run(FlashSaleServiceApplication.class, args);
    }
}
