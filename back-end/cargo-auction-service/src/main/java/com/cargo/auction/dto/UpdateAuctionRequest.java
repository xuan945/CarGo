package com.cargo.auction.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * PATCH /api/v1/auctions/{id} 编辑拍卖草稿的请求 DTO，不对应数据库表
 *
 * - startAt、endAt：拍卖时间窗口。
 * - startingPrice、reservePrice、minIncrement：起拍价、保留价和最小加价。
 * - extensionThresholdSeconds、extensionSeconds：触发延时的剩余秒数与延长秒数。
 * - version：当前乐观锁版本。
 * reservePrice 为高度敏感字段，禁止写入日志或公开响应。
 */
public record UpdateAuctionRequest(
        @NotNull @Future Instant startAt,
        @NotNull @Future Instant endAt,
        @NotNull @DecimalMin("0.01") @Digits(integer = 16, fraction = 2) BigDecimal startingPrice,
        @NotNull @DecimalMin("0.01") @Digits(integer = 16, fraction = 2) BigDecimal reservePrice,
        @NotNull @DecimalMin("0.01") @Digits(integer = 16, fraction = 2) BigDecimal minIncrement,
        @NotNull @Positive Integer extensionThresholdSeconds,
        @NotNull @Positive Integer extensionSeconds,
        @NotNull @PositiveOrZero Long version
) { }
