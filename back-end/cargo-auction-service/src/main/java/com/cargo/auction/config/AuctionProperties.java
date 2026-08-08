package com.cargo.auction.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 拍卖服务受信调用、内部接口和竞价限流配置。 */
@ConfigurationProperties(prefix = "cargo.auction")
public record AuctionProperties(
        String vehicleBaseUrl,
        String vehicleInternalToken,
        String organizationBaseUrl,
        String organizationInternalToken,
        String authBaseUrl,
        String authInternalToken,
        String permissionBaseUrl,
        String permissionInternalToken,
        String internalToken,
        int bidRateLimitPerSecond,
        long idempotencyTtlSeconds,
        String webSocketAllowedOriginPatterns,
        long schedulerIntervalMs
) { }
