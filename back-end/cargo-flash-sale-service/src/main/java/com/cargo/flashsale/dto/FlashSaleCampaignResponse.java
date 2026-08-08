package com.cargo.flashsale.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** 新车秒杀活动公开响应 */
public record FlashSaleCampaignResponse(long id,long vehicleId,String title,BigDecimal fixedPrice,int totalStock,int remainingStock,Instant startAt,Instant endAt,String status,long version) { }
