package com.cargo.auction.dto;

import java.util.List;

/**
 * 拍卖大厅或卖方管理列表的分页响应 DTO，不对应数据库表
 *
 * - items：当前页拍卖快照。
 * - total：符合条件的总数。
 * - page、pageSize：规范化后的页码和每页数量。
 */
public record AuctionPageResponse(
        List<AuctionResponse> items,
        long total,
        int page,
        int pageSize
) { }
