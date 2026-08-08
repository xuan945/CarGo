package com.cargo.flashsale.dto;

import java.math.BigDecimal;

/** 秒杀库存预占成功后的可靠订单消息 */
public record FlashSaleOrderEvent(String orderNo,long campaignId,long customerUserId,BigDecimal fixedPrice) { }
