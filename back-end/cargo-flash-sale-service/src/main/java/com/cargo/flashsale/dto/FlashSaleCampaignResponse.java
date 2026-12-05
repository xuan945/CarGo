package com.cargo.flashsale.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * 新车秒杀活动公开响应 DTO
 *
 * 本 DTO 不对应数据库表，只返回消费者查看活动所需的数据。
 *
 * - id：活动主键。
 * - vehicleId：参与活动的新车车源主键。
 * - title：活动展示标题。
 * - fixedPrice：秒杀固定成交价。
 * - totalStock：活动总库存。
 * - remainingStock：Redis 权威库存计算出的当前剩余库存。
 * - startAt、endAt：活动有效时间窗口。
 * - status：活动生命周期状态。
 * - version：活动乐观锁版本，供管理端更新使用。
 */
public record FlashSaleCampaignResponse(
        long id,
        long vehicleId,
        String title,
        BigDecimal fixedPrice,
        int totalStock,
        int remainingStock,
        Instant startAt,
        Instant endAt,
        String status,
        long version
) { }
