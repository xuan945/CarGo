package com.cargo.flashsale.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;

/** 内部创建新车秒杀活动请求 */
public record CreateFlashSaleCampaignRequest(long tenantId,long organizationId,long vehicleId,@NotBlank String title,
        @NotNull @DecimalMin("0.01") BigDecimal fixedPrice,@Min(1) int totalStock,
        @NotNull Instant startAt,@NotNull Instant endAt) { }
