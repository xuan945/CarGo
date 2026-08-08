package com.cargo.flashsale.dto;

import java.util.List;

/** 秒杀订单后台分页响应 DTO，不对应数据库表。 */
public record FlashSaleOrderPageResponse(List<FlashSaleOrderRecordResponse> items, long total, int page, int pageSize) { }
