package com.cargo.auction.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * POST /api/v1/auctions/{id}/bids 竞价请求 DTO，不对应数据库表
 *
 * - amount：报价金额，最多两位小数。
 * - clientBidAt：客户端展示时间，不作为竞价判定时间。
 * 请求不得包含其他用户身份或卖方敏感价格。
 */
public record PlaceBidRequest(
        @NotNull @DecimalMin("0.01") @Digits(integer = 16, fraction = 2) BigDecimal amount,
        Instant clientBidAt
) { }
