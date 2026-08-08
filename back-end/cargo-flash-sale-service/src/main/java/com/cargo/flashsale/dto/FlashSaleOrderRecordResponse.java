package com.cargo.flashsale.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * 秒杀订单后台读取响应 DTO
 *
 * 不对应数据库表，消费用户标识不对外返回
 */
public record FlashSaleOrderRecordResponse(String orderNo, long campaignId, BigDecimal fixedPrice, String status, Instant createdAt) { }
