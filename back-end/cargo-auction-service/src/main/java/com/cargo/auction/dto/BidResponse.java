package com.cargo.auction.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * 成功竞价响应 DTO，不对应数据库表
 *
 * - bidNo、auctionId：出价号和拍卖主键。
 * - amount、version：被接受的金额和单拍卖递增版本。
 * - endAt、extended：最新结束时间和本次是否触发延时。
 * - leading：当前用户是否领先。
 * 本 DTO 不返回其他竞价用户身份或保留价。
 */
public record BidResponse(
        String bidNo,
        long auctionId,
        BigDecimal amount,
        long version,
        Instant endAt,
        boolean leading,
        boolean extended
) { }
