package com.cargo.auction.dto;

import java.util.List;

/**
 * 拍卖出价记录的后台分页响应 DTO
 *
 * 不对应数据库表，仅允许拥有 auction_bid:read 权限的后台用户读取
 *
 * - items：当前页匿名化出价记录
 * - total：记录总数
 * - page、pageSize：规范化分页参数
 */
public record AuctionBidPageResponse(List<AuctionBidRecordResponse> items, long total, int page, int pageSize) { }
