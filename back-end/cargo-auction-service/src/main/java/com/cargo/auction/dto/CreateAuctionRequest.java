package com.cargo.auction.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * POST /api/v1/auctions 创建拍卖草稿的请求 DTO，不对应数据库表
 *
 * 归属租户和组织从车辆服务获取，不接受客户端传入
 * - preOwnedVehicleId：已发布二手车车源主键。
 * - startAt、endAt：计划竞价时间窗口。
 * - startingPrice、reservePrice、minIncrement：起拍价、保留价和最小加价。
 * - extensionThresholdSeconds、extensionSeconds：触发延时的剩余秒数与延长秒数。
 * reservePrice 是高度敏感字段，公开接口不得返回
 */
public record CreateAuctionRequest(
        @NotNull @Positive Long preOwnedVehicleId,
        @NotNull @Future Instant startAt,
        @NotNull @Future Instant endAt,
        @NotNull @DecimalMin("0.01") @Digits(integer = 16, fraction = 2) BigDecimal startingPrice,
        @NotNull @DecimalMin("0.01") @Digits(integer = 16, fraction = 2) BigDecimal reservePrice,
        @NotNull @DecimalMin("0.01") @Digits(integer = 16, fraction = 2) BigDecimal minIncrement,
        @NotNull @Positive Integer extensionThresholdSeconds,
        @NotNull @Positive Integer extensionSeconds
) { }
