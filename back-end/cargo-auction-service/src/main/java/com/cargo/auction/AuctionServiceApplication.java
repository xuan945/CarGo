package com.cargo.auction;

import com.cargo.common.time.BusinessTime;
import com.cargo.auction.config.AuctionProperties;
import com.cargo.auction.config.JwtProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 二手车拍卖编排与竞价服务启动入口。 */
@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({AuctionProperties.class, JwtProperties.class})
public class AuctionServiceApplication {
    public static void main(String[] args) {
        BusinessTime.forceDefaultZone();
        SpringApplication.run(AuctionServiceApplication.class, args);
    }
}
