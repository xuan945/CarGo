package com.cargo.auction.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * POST /api/v1/auctions/{id}/confirm-result 卖方结果确认 DTO，不对应数据库表
 *
 * - accepted：true 确认成交，false 拒绝成交。
 * - version：当前乐观锁版本。
 */
public record ConfirmAuctionResultRequest(
        @NotNull Boolean accepted,
        @NotNull @PositiveOrZero Long version
) { }
