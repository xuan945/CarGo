package com.cargo.auction.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * 拍卖详情响应 DTO，不对应数据库表
 *
 * reservePrice 仅向通过管理授权的卖方返回
 * leading 只表示当前登录用户是否领先，不暴露其他竞价人身份
 * - id、auctionNo、preOwnedVehicleId、organizationId：拍卖、业务号、车源和卖方门店标识。
 * - auctionType：一期固定为 ENGLISH。
 * - startingPrice、reservePrice、minIncrement、currentPrice：价格规则与当前价。
 * - startAt、endAt：当前有效时间窗口。
 * - extensionThresholdSeconds、extensionSeconds：自动延时规则。
 * - status、bidVersion、version：状态、出价版本和管理版本。
 * - leading：当前登录用户是否领先。
 */
public record AuctionResponse(
        long id,
        String auctionNo,
        long preOwnedVehicleId,
        long organizationId,
        String auctionType,
        BigDecimal startingPrice,
        BigDecimal reservePrice,
        BigDecimal minIncrement,
        BigDecimal currentPrice,
        Instant startAt,
        Instant endAt,
        int extensionThresholdSeconds,
        int extensionSeconds,
        String status,
        long bidVersion,
        long version,
        boolean leading
) { }
