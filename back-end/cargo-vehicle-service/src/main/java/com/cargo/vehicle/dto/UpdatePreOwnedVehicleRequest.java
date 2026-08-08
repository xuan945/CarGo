package com.cargo.vehicle.dto;

import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** 更新二手车草稿请求 DTO，仅 DRAFT 状态可修改 */
public record UpdatePreOwnedVehicleRequest(
        String brand,
        String series,
        String model,
        @Positive BigDecimal listedPrice,
        Long version
) { }
