package com.cargo.flashsale.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * 后台修改秒杀草稿的请求 DTO
 *
 * 不对应数据库表，只允许修改尚未发布且未产生订单的活动
 *
 * - title：活动标题
 * - fixedPrice：固定成交价格
 * - totalStock：总库存，不能低于已售库存
 * - startAt、endAt：活动时间窗口
 * - version：乐观锁版本
 */
public record UpdateFlashSaleCampaignRequest(
        @NotBlank String title,
        @NotNull @DecimalMin("0.01") BigDecimal fixedPrice,
        @Min(1) int totalStock,
        @NotNull Instant startAt,
        @NotNull Instant endAt,
        long version
) { }
