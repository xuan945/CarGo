package com.cargo.auction.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * 拍卖出价记录读取接口的响应 DTO
 *
 * 不对应数据库表，不返回竞买用户标识，避免向管理端之外泄露交易身份
 *
 * - bidNo：出价流水号
 * - auctionId：所属拍卖标识
 * - amount：本次出价金额
 * - bidVersion：价格快照版本
 * - acceptedAt：服务端接受出价的时间
 */
public record AuctionBidRecordResponse(
        String bidNo,
        long auctionId,
        BigDecimal amount,
        long bidVersion,
        Instant acceptedAt
) { }
