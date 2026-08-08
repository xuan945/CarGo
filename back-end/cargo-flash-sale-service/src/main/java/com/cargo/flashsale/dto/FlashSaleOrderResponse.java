package com.cargo.flashsale.dto;

/** 秒杀受理响应；订单由可靠队列异步落库 */
public record FlashSaleOrderResponse(String orderNo,long campaignId,String status) { }
